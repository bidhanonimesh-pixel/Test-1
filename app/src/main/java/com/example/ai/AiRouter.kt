package com.example.ai

import android.util.Log
import com.example.data.AiProvider
import com.example.data.EmotionBucketEntity
import com.example.data.OmniSettings
import com.example.data.PersonaId
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AiRouter"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiRouterResult(
    val text: String,
    val newMood: String,
    val providerUsed: String,
    val errorNote: String? = null,
    val extractedName: String? = null
)

class AiRouter {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private fun buildGeminiModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    suspend fun generateReply(
        userMessage: String,
        settings: OmniSettings,
        memorySummary: String,
        extraBuckets: List<EmotionBucketEntity>,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult {
        val persona = settings.persona
        val extractedName = EmotionalEngine.extractUserName(userMessage)
        val systemPrompt = buildString {
            append(persona.systemPrompt)
            append("\nUser name: ${extractedName ?: settings.userName}.")
            append("\nPreferred language code: ${settings.languageCode} (respond naturally in Bengali if bn-BD).")
            if (memorySummary.isNotBlank()) append("\nRemembered context: $memorySummary.")
            append("\nReturn ONLY plain spoken dialogue (1-3 sentences, zero markdown, zero bullets).")
        }

        return when (settings.provider) {
            AiProvider.DEMO -> {
                val res = EmotionalEngine.generateReply(userMessage, persona, settings.userName, extraBuckets)
                AiRouterResult(res.text, res.newMood, "Demo", extractedName = res.extractedName)
            }
            AiProvider.GEMINI_LIVE -> callGeminiWithFailover(
                userMessage = userMessage,
                systemPrompt = systemPrompt,
                persona = persona,
                extractedName = extractedName,
                recentContext = recentContext
            )
            AiProvider.OPENROUTER -> callOpenRouter(
                userMessage = userMessage,
                systemPrompt = systemPrompt,
                settings = settings,
                extractedName = extractedName,
                extraBuckets = extraBuckets
            )
            AiProvider.CLAUDE_PROXY -> callServerClaudeProxy(
                userMessage = userMessage,
                systemPrompt = systemPrompt,
                settings = settings,
                extractedName = extractedName,
                extraBuckets = extraBuckets
            )
        }
    }

    private suspend fun callGeminiWithFailover(
        userMessage: String,
        systemPrompt: String,
        persona: PersonaId,
        extractedName: String?,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult {
        val primary = buildGeminiModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = buildGeminiModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        val promptText = buildString {
            recentContext.takeLast(6).forEach { (sender, txt) ->
                append(if (sender == "user") "User: " else "You: ")
                append(txt).append('\n')
            }
            append("User: ").append(userMessage)
        }

        suspend fun runModel(model: GenerativeModel): String {
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            return sb.toString().trim()
        }

        return try {
            val text = try {
                withTimeout(PRIMARY_TIMEOUT_MS) { runModel(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary gemini-4-hydrogen timed out; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { runModel(fallback) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e)) throw e
                Log.w(TAG, "Primary Gemini hit transient error; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { runModel(fallback) }
            }
            if (text.isBlank()) {
                val emo = EmotionalEngine.generateReply(userMessage, persona, "", emptyList())
                AiRouterResult(emo.text, emo.newMood, "Gemini", "Empty model response", extractedName)
            } else {
                val inferredMood = inferMood(userMessage, text, persona)
                AiRouterResult(text, inferredMood, "Gemini", extractedName = extractedName)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini AI Logic request failed", e)
            val errMsg = e.localizedMessage ?: "Gemini connection failed"
            AiRouterResult(
                text = "দুঃখিত, এই মুহূর্তে Gemini সার্ভারে সমস্যা হচ্ছে ($errMsg)। Settings থেকে Demo মোড বেছে নিতে পারো অথবা আবার চেষ্টা করো।",
                newMood = persona.defaultMood,
                providerUsed = "Gemini",
                errorNote = errMsg,
                extractedName = extractedName
            )
        }
    }

    private suspend fun callOpenRouter(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        if (settings.openRouterKey.isBlank()) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(
                fb.text, fb.newMood, "Demo (No OR Key)",
                errorNote = "OpenRouter API key missing in Settings",
                extractedName = extractedName
            )
        }
        try {
            val payload = JSONObject().apply {
                put("model", settings.openRouterModel.ifBlank { "openai/gpt-4o-mini" })
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userMessage))
                })
            }
            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/chat/completions")
                .addHeader("Authorization", "Bearer ${settings.openRouterKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val text = JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
                AiRouterResult(text, inferMood(userMessage, text, settings.persona), "OpenRouter", extractedName = extractedName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "OpenRouter call failed", e)
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Fallback", e.message, extractedName)
        }
    }

    private suspend fun callServerClaudeProxy(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        val baseUrl = settings.serverUrl.trimEnd('/')
        if (baseUrl.isBlank()) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(fb.text, fb.newMood, "Demo (No Server)", "Server URL empty", extractedName)
        }
        try {
            val payload = JSONObject().apply {
                put("provider", "anthropic")
                put("system", systemPrompt)
                put("persona", settings.persona.key)
                put("message", userMessage)
            }
            val request = Request.Builder()
                .url("$baseUrl/api/chat")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val json = JSONObject(body)
                val text = json.optString("reply").ifBlank { json.optString("text") }
                AiRouterResult(text, json.optString("mood", settings.persona.defaultMood), "Claude", extractedName = extractedName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Claude proxy failed", e)
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Fallback", e.message, extractedName)
        }
    }

    private fun inferMood(userMsg: String, reply: String, persona: PersonaId): String {
        val combined = "$userMsg $reply".lowercase()
        return when {
            listOf("মিস", "একা", "miss", "কষ্ট").any { it in combined } -> "🥺 আবেগপ্রবণ"
            listOf("ভালোবাসি", "আদর", "love", "হৃদয়").any { it in combined } -> "💗 রোমান্টিক ও উষ্ণ"
            listOf("অভিমান", "রাগ", "সরি", "sorry").any { it in combined } -> "😤 একটু অভিমানী"
            listOf("ক্লান্ত", "মন খারাপ", "চাপ", "stress", "tired").any { it in combined } -> "🫂 সহমর্মী ও কোমল"
            listOf("খাও", "খেয়ে", "ঘুম", "পানি", "eat", "sleep").any { it in combined } -> "🌸 যত্নশীল"
            listOf("হাস", "মজা", "হাহা", "joke").any { it in combined } -> "😂 খুনসুটি মুডে"
            persona == PersonaId.RIVAL -> "⚡ চ্যালেঞ্জিং"
            else -> persona.defaultMood
        }
    }
}
