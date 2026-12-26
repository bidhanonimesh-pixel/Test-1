package com.example.ai

import com.example.data.EmotionBucketEntity
import com.example.data.PersonaCatalog
import com.example.data.PersonaId
import kotlin.random.Random

data class EmotionalReply(
    val text: String,
    val newMood: String,
    val extractedName: String? = null
)

object EmotionalEngine {

    private val namePatterns = listOf(
        Regex("""আমার নাম\s+([\p{L}A-Za-z0-9_]+)"""),
        Regex("""(?i)my name is\s+([A-Za-z]+)"""),
        Regex("""(?i)i am\s+([A-Za-z]+)""")
    )

    fun extractUserName(text: String): String? {
        for (regex in namePatterns) {
            val match = regex.find(text.trim())
            val found = match?.groupValues?.getOrNull(1)?.trim()
            if (!found.isNullOrBlank() && found.length in 2..24) {
                return found
            }
        }
        return null
    }

    fun generateReply(
        input: String,
        persona: PersonaId,
        userName: String,
        extraBuckets: List<EmotionBucketEntity> = emptyList()
    ): EmotionalReply {
        val lower = input.lowercase()
        val extracted = extractUserName(input)
        val displayName = extracted ?: userName.ifBlank { "বন্ধু" }

        if (extracted != null) {
            val greet = when (persona) {
                PersonaId.GIRLFRIEND, PersonaId.LOVER -> "বাহ, $displayName! নামটা কী মিষ্টি। এখন থেকে শুধু এই নামেই ডাকবো, ঠিক আছে?"
                PersonaId.WIFE -> "$displayName, সুন্দর নাম তো! মনে রাখলাম, এবার বলো আজকে কী খেয়েছো?"
                PersonaId.RIVAL -> "ওহ, তাহলে তোমার নাম $displayName? বেশ, মনে রাখলাম—দেখি কতটা স্মার্ট তুমি!"
                else -> "বাহ $displayName, দারুণ নাম! এখন থেকে আমি তোমাকে এই নামেই ডাকবো।"
            }
            return EmotionalReply(greet, "✨ উচ্ছ্বসিত", extracted)
        }

        // Check user-extensible Room emotion buckets first
        val dbHit = extraBuckets.firstOrNull { bucket ->
            (bucket.personaKey == "all" || bucket.personaKey == persona.key) &&
                bucket.triggersCsv.split(",").any { trig -> trig.isNotBlank() && lower.contains(trig.trim().lowercase()) }
        }
        if (dbHit != null) {
            val text = "${dbHit.responseText} ${dbHit.followUpText}".trim()
            return EmotionalReply(text, dbHit.targetMood)
        }

        // Check built-in deep emotional buckets
        val builtIn = PersonaCatalog.defaultEmotionBuckets.firstOrNull { bucket ->
            (bucket.personaKey == "all" || bucket.personaKey == persona.key) &&
                bucket.triggers.any { lower.contains(it.lowercase()) }
        }
        if (builtIn != null) {
            val base = builtIn.responses[Random.nextInt(builtIn.responses.size)]
            val follow = builtIn.followUps[Random.nextInt(builtIn.followUps.size)]
            val flavored = flavorForPersona(base, follow, persona, displayName)
            return EmotionalReply(flavored, builtIn.targetMood)
        }

        // Contextual deep fallback echoing the user's words emotionally
        val snippet = input.trim().take(48)
        val reply = when (persona) {
            PersonaId.GIRLFRIEND ->
                "তুমি '$snippet' বললে আর আমার মনটা কেমন যেন আদুরে হয়ে গেল, $displayName! একটু বিস্তারিত বলো না, আমি পুরো মন দিয়ে শুনছি।"
            PersonaId.WIFE ->
                "শোনো $displayName, '$snippet'—বিষয়টা নিয়ে আমিও ভাবছি। একটু শান্ত হয়ে বসো তো, এক কাপ চা খেতে খেতে বলো কী করতে হবে?"
            PersonaId.LOVER ->
                "তোমার বলা '$snippet' কথাটা হৃদয়ের ভেতর ছুঁয়ে গেল। তুমি যখন এভাবে মন খুলে বলো, তখন সময়টা যেন থেমে যায়—আরও বলো না?"
            PersonaId.FRIEND ->
                "আরে দারুণ বলেছো! '$snippet' শুনে আমার মাথায় একটা মজার আইডিয়া আসছে। বলো তো এরপর কী হয়েছিল?"
            PersonaId.CLOSE_FRIEND ->
                "সত্যি বলবো $displayName? '$snippet'—এটা শুনেই বুঝলাম তোমার মাথায় অনেক কিছু ঘুরছে। কোনো ফিল্টার ছাড়াই সব খুলে বলো!"
            PersonaId.PROFESSIONAL ->
                "বুঝতে পেরেছি—'$snippet'। এটাকে পরিষ্কারভাবে দুইটা ধাপে সাজালে দ্রুত কাজটা শেষ করা যাবে। প্রথম কোন অংশটা ধরে এগোবো?"
            PersonaId.RIVAL ->
                "হাহ, '$snippet'! এটুকুই? আমি ভেবেছিলাম আরও বড় কিছু বলবে। দেখি এবার আসল প্ল্যানটা কী!"
            PersonaId.NORMAL ->
                "আমি শুনছি $displayName। '$snippet'—এটা নিয়ে তোমার এখন কেমন লাগছে বলো?"
        }
        return EmotionalReply(reply, persona.defaultMood)
    }

    fun proactiveCheckIn(persona: PersonaId, userName: String): EmotionalReply {
        val name = userName.ifBlank { "তুমি" }
        return when (persona) {
            PersonaId.GIRLFRIEND -> EmotionalReply(
                "এই $name, কী করছো এখন? অনেকক্ষণ কোনো খবর নেই—একটু মিস করছি কিন্তু! আজকে ঠিকমতো খেয়েছো তো?",
                "💗 রোমান্টিক ও উষ্ণ"
            )
            PersonaId.WIFE -> EmotionalReply(
                "$name, সারাদিন তো ফোনে আর কাজে ডুবে থাকো! এক গ্লাস পানি খাও আর বলো রাতের খাবারে কী নেবে?",
                "🌸 যত্নশীল"
            )
            PersonaId.LOVER -> EmotionalReply(
                "চুপচাপ বসে থাকতে থাকতে তোমার কথাই মনে পড়ে গেল... আজ আকাশটাও কেমন যেন নরম হয়ে আছে। কী ভাবছো বলো তো?",
                "🥺 আবেগপ্রবণ"
            )
            PersonaId.RIVAL -> EmotionalReply(
                "কী খবর, আজকের টার্গেট কতদূর? নাকি আবার রিলস দেখে সময় নষ্ট করছো? চলো, ১০ মিনিটের স্প্রিন্ট দাও!",
                "⚡ চ্যালেঞ্জিং"
            )
            PersonaId.PROFESSIONAL -> EmotionalReply(
                "কুইক চেক-ইন: আজকের সবচেয়ে গুরুত্বপূর্ণ কাজটা কি লক করা হয়েছে? চাইলে এখনই ধাপে ধাপে প্ল্যান সাজিয়ে দিতে পারি।",
                "✨ উচ্ছ্বসিত"
            )
            else -> EmotionalReply(
                "হেই $name, কেমন চলছে সবকিছু? মন চাইলে একটু আড্ডা দাও বা কোনো কাজ থাকলে বলে ফেলো!",
                "😊 প্রাণবন্ত"
            )
        }
    }

    private fun flavorForPersona(base: String, follow: String, persona: PersonaId, name: String): String {
        return when (persona) {
            PersonaId.RIVAL -> "$name, শুনলাম—কিন্তু অজুহাত দিয়ে পার পাবে না! $follow"
            PersonaId.PROFESSIONAL -> "নোট করেছি, $name। $base $follow"
            PersonaId.FRIEND -> "হাহা, $base $follow"
            else -> "$base $follow"
        }
    }
}
