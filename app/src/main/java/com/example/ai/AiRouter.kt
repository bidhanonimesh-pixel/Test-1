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
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun buildGeminiModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun isTransientFailure(e: Throwable): Boolean {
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

        return try {
            when (settings.provider) {
                AiProvider.DEMO -> {
                    val res = EmotionalEngine.generateReply(userMessage, persona, settings.userName, extraBuckets)
                    AiRouterResult(res.text, res.newMood, "Demo", extractedName = res.extractedName)
                }
                AiProvider.GEMINI_API_KEY -> callGeminiRestApi(
                    userMessage = userMessage,
                    systemPrompt = systemPrompt,
                    settings = settings,
                    extractedName = extractedName,
                    extraBuckets = extraBuckets,
                    recentContext = recentContext
                )
                AiProvider.GEMINI_LIVE -> callFirebaseGeminiWithFailover(
                    userMessage = userMessage,
                    systemPrompt = systemPrompt,
                    settings = settings,
                    extractedName = extractedName,
                    extraBuckets = extraBuckets,
                    recentContext = recentContext
                )
                AiProvider.OPENROUTER -> callOpenRouter(
                    userMessage = userMessage,
                    systemPrompt = systemPrompt,
                    settings = settings,
                    extractedName = extractedName,
                    extraBuckets = extraBuckets,
                    recentContext = recentContext
                )
                AiProvider.CLAUDE_DIRECT -> callAnthropicDirect(
                    userMessage = userMessage,
                    systemPrompt = systemPrompt,
                    settings = settings,
                    extractedName = extractedName,
                    extraBuckets = extraBuckets,
                    recentContext = recentContext
                )
                AiProvider.CLAUDE_PROXY -> callServerClaudeProxy(
                    userMessage = userMessage,
                    systemPrompt = systemPrompt,
                    settings = settings,
                    extractedName = extractedName,
                    extraBuckets = extraBuckets
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected AiRouter failure", t)
            val fb = EmotionalEngine.generateReply(userMessage, persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Fallback", t.localizedMessage ?: "Unknown API error", extractedName)
        }
    }

    suspend fun testProviderConnection(settings: OmniSettings): Pair<Boolean, String> {
        val result = generateReply(
            userMessage = "হ্যালো! সংক্ষেপে শুধু বলো 'কাজ করছে'।" ,
            settings = settings,
            memorySummary = "",
            extraBuckets = emptyList(),
            recentContext = emptyList()
        )
        return if (result.errorNote == null) {
            true to "✅ ${result.providerUsed} সংযুক্ত! উত্তর: ${result.text.take(80)}"
        } else {
            false to "⚠️ ${result.providerUsed}: ${result.errorNote}"
        }
    }

    private suspend fun callGeminiRestApi(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isBlank()) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(
                fb.text, fb.newMood, "Gemini Key",
                errorNote = "Settings-এ Gemini API Key বসাও (AIza...)",
                extractedName = extractedName
            )
        }
        val modelId = settings.geminiModel.trim().ifBlank { "gemini-2.5-flash" }
        try {
            val contents = JSONArray()
            recentContext.takeLast(6).forEach { (sender, txt) ->
                if (txt.isNotBlank()) {
                    contents.put(
                        JSONObject()
                            .put("role", if (sender == "user") "user" else "model")
                            .put("parts", JSONArray().put(JSONObject().put("text", txt)))
                    )
                }
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            )

            val payload = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                put("contents", contents)
                put("generationConfig", JSONObject().put("temperature", 0.85).put("maxOutputTokens", 350))
            }

            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractErrorMessage(body, "HTTP ${resp.code}")
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "Gemini Key", "HTTP ${resp.code}: $detail", extractedName)
                }
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                val text = buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                            if (t.isNotBlank()) append(t)
                        }
                    }
                }.trim()

                if (text.isBlank()) {
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "Gemini Key", "Empty response from $modelId", extractedName)
                }
                AiRouterResult(text, inferMood(userMessage, text, settings.persona), "Gemini ($modelId)", extractedName = extractedName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct Gemini REST failed", e)
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Gemini Key", e.localizedMessage ?: "Network error", extractedName)
        }
    }

    private suspend fun callFirebaseGeminiWithFailover(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult {
        val persona = settings.persona
        return try {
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

            val text = try {
                withTimeout(PRIMARY_TIMEOUT_MS) { runModel(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary gemini-4-hydrogen timed out; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { runModel(fallback) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isTransientFailure(t)) throw t
                Log.w(TAG, "Primary Gemini hit transient error; failing over", t)
                withTimeout(FALLBACK_TIMEOUT_MS) { runModel(fallback) }
            }
            if (text.isBlank()) {
                val emo = EmotionalEngine.generateReply(userMessage, persona, settings.userName, extraBuckets)
                AiRouterResult(emo.text, emo.newMood, "Gemini (Firebase)", "Empty model response", extractedName)
            } else {
                AiRouterResult(text, inferMood(userMessage, text, persona), "Gemini (Firebase)", extractedName = extractedName)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase Gemini AI Logic request failed", t)
            // If user also pasted a direct Gemini API key, automatically fall back to it!
            if (settings.geminiApiKey.isNotBlank()) {
                return callGeminiRestApi(userMessage, systemPrompt, settings, extractedName, extraBuckets, recentContext)
            }
            val errMsg = t.localizedMessage ?: "Firebase App Check / network error"
            val fb = EmotionalEngine.generateReply(userMessage, persona, settings.userName, extraBuckets)
            AiRouterResult(
                text = fb.text,
                newMood = fb.newMood,
                providerUsed = "Gemini (Firebase)",
                errorNote = "$errMsg — Settings থেকে 'Gemini (API Key)' বেছে নিয়ে নিজের key বসাতে পারো।",
                extractedName = extractedName
            )
        }
    }

    private suspend fun callOpenRouter(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        val apiKey = settings.openRouterKey.trim()
        if (apiKey.isBlank()) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(
                fb.text, fb.newMood, "OpenRouter",
                errorNote = "Settings-এ OpenRouter API key বসাও (sk-or-...)",
                extractedName = extractedName
            )
        }
        try {
            val messagesArr = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                recentContext.takeLast(4).forEach { (sender, txt) ->
                    if (txt.isNotBlank()) {
                        put(JSONObject().put("role", if (sender == "user") "user" else "assistant").put("content", txt))
                    }
                }
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
            val payload = JSONObject().apply {
                put("model", settings.openRouterModel.trim().ifBlank { "openai/gpt-4o-mini" })
                put("messages", messagesArr)
            }
            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("HTTP-Referer", "https://omnipersona.app")
                .addHeader("X-Title", "OmniPersona AI")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractErrorMessage(body, "HTTP ${resp.code}")
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "OpenRouter", "HTTP ${resp.code}: $detail", extractedName)
                }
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
            AiRouterResult(fb.text, fb.newMood, "OpenRouter", e.localizedMessage ?: "Network error", extractedName)
        }
    }

    private suspend fun callAnthropicDirect(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>,
        recentContext: List<Pair<String, String>>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        val apiKey = settings.claudeApiKey.trim()
        if (apiKey.isBlank()) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(
                fb.text, fb.newMood, "Claude",
                errorNote = "Settings-এ Anthropic Claude API key বসাও (sk-ant-...)",
                extractedName = extractedName
            )
        }
        try {
            val messagesArr = JSONArray().apply {
                recentContext.takeLast(4).forEach { (sender, txt) ->
                    if (txt.isNotBlank()) {
                        put(JSONObject().put("role", if (sender == "user") "user" else "assistant").put("content", txt))
                    }
                }
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
            val payload = JSONObject().apply {
                put("model", settings.claudeModel.trim().ifBlank { "claude-sonnet-4-20250514" })
                put("max_tokens", 350)
                put("system", systemPrompt)
                put("messages", messagesArr)
            }
            val request = Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractErrorMessage(body, "HTTP ${resp.code}")
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "Claude", "HTTP ${resp.code}: $detail", extractedName)
                }
                val text = JSONObject(body)
                    .getJSONArray("content")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()
                AiRouterResult(text, inferMood(userMessage, text, settings.persona), "Claude", extractedName = extractedName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct Anthropic call failed", e)
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Claude", e.localizedMessage ?: "Network error", extractedName)
        }
    }

    private suspend fun callServerClaudeProxy(
        userMessage: String,
        systemPrompt: String,
        settings: OmniSettings,
        extractedName: String?,
        extraBuckets: List<EmotionBucketEntity>
    ): AiRouterResult = withContext(Dispatchers.IO) {
        val baseUrl = settings.serverUrl.trim().trimEnd('/')
        if (baseUrl.isBlank() || (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://"))) {
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            return@withContext AiRouterResult(fb.text, fb.newMood, "Server Proxy", "সঠিক Server URL দাও (http://...)", extractedName)
        }
        try {
            val payload = JSONObject().apply {
                put("provider", "anthropic")
                put("system", systemPrompt)
                put("persona", settings.persona.key)
                put("message", userMessage)
                put("model", settings.claudeModel.trim().ifBlank { "claude-sonnet-4-20250514" })
                if (settings.claudeApiKey.isNotBlank()) put("api_key", settings.claudeApiKey.trim())
            }
            val request = Request.Builder()
                .url("$baseUrl/api/chat")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = extractErrorMessage(body, "HTTP ${resp.code}")
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "Server Proxy", "HTTP ${resp.code}: $detail", extractedName)
                }
                val json = JSONObject(body)
                val text = json.optString("reply").ifBlank { json.optString("text") }.trim()
                if (text.isBlank()) {
                    val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
                    return@withContext AiRouterResult(fb.text, fb.newMood, "Server Proxy", "Empty server reply", extractedName)
                }
                AiRouterResult(text, json.optString("mood", settings.persona.defaultMood), "Claude Proxy", extractedName = extractedName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Claude proxy failed", e)
            val fb = EmotionalEngine.generateReply(userMessage, settings.persona, settings.userName, extraBuckets)
            AiRouterResult(fb.text, fb.newMood, "Server Proxy", e.localizedMessage ?: "Cannot reach server", extractedName)
        }
    }

    private fun extractErrorMessage(body: String, fallback: String): String {
        if (body.isBlank()) return fallback
        return try {
            val json = JSONObject(body)
            when {
                json.has("error") -> {
                    val err = json.get("error")
                    if (err is JSONObject) err.optString("message", fallback) else err.toString()
                }
                json.has("detail") -> json.optString("detail", fallback)
                else -> body.take(120)
            }
        } catch (_: Exception) {
            body.take(120)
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
