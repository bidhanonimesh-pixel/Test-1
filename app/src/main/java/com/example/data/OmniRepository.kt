package com.example.data

import kotlinx.coroutines.flow.Flow

class OmniRepository(private val db: OmniDatabase) {
    val messages: Flow<List<ChatMessageEntity>> = db.chatDao().observeMessages()
    val memories: Flow<List<MemoryEntity>> = db.memoryDao().observeMemories()
    val files: Flow<List<GeneratedFileEntity>> = db.fileDao().observeFiles()
    val evolveHistory: Flow<List<EvolutionPatchEntity>> = db.evolveDao().observeHistory()
    val skills: Flow<List<SkillEntity>> = db.skillDao().observeSkills()
    val emotionBuckets: Flow<List<EmotionBucketEntity>> = db.emotionDao().observeBuckets()

    suspend fun seedDefaultsIfEmpty() {
        if (db.skillDao().count() == 0) {
            val defaults = listOf(
                SkillEntity("wa_msg", "WhatsApp Auto-Messenger", "Voice command দিয়ে WhatsApp মেসেজ ড্রাফট ও টাইপ করে।", "Messaging", true),
                SkillEntity("screen_vision", "Screen Vision & OCR", "রিয়েল-টাইম স্ক্রিন নোড ও কন্টেক্সট বিশ্লেষণ।", "Vision", true),
                SkillEntity("apex_gen", "Salesforce Apex Generator", "ক্লিন Apex ক্লাস ও ট্রিগার কোড তৈরি করে।", "Coding", true),
                SkillEntity("yt_comment", "YouTube Commenter", "খোলা ভিডিওতে কমেন্ট লিখে ও স্ক্রল করে।", "Automation", false),
                SkillEntity("other_ai_bridge", "Other AI Bridge", "অনুমোদনসহ অন্য AI অ্যাপ খুলে উত্তর তুলনা করে।", "Bridge", false),
                SkillEntity("web_plugin", "Web Plugin Connector", "FastAPI ব্যাকএন্ড ও কাস্টম ওয়েব টুল সিঙ্ক করে।", "Plugin", true)
            )
            defaults.forEach { db.skillDao().upsert(it) }
        }
        if (db.emotionDao().count() == 0) {
            val seedBuckets = PersonaCatalog.defaultEmotionBuckets.map {
                EmotionBucketEntity(
                    bucketId = it.bucketId,
                    personaKey = it.personaKey,
                    triggersCsv = it.triggers.joinToString(","),
                    targetMood = it.targetMood,
                    responseText = it.responses.first(),
                    followUpText = it.followUps.first()
                )
            }
            db.emotionDao().upsertAll(seedBuckets)
        }
    }

    suspend fun addMessage(sender: String, personaKey: String, mood: String, text: String, fromVoice: Boolean = false) {
        db.chatDao().insert(
            ChatMessageEntity(
                sender = sender,
                personaKey = personaKey,
                mood = mood,
                text = text,
                fromVoice = fromVoice
            )
        )
    }

    suspend fun clearChat() = db.chatDao().clearAll()

    suspend fun addMemory(category: String, content: String) {
        if (content.isNotBlank()) {
            db.memoryDao().insert(MemoryEntity(category = category, content = content.trim()))
        }
    }

    suspend fun deleteMemory(id: Long) = db.memoryDao().deleteById(id)

    suspend fun saveFile(name: String, ext: String, content: String, existingId: Long = 0L): Long =
        db.fileDao().upsert(
            GeneratedFileEntity(
                id = existingId,
                fileName = name.ifBlank { "omnipersona_file" },
                formatExt = ext,
                content = content,
                updatedAt = System.currentTimeMillis()
            )
        )

    suspend fun deleteFile(id: Long) = db.fileDao().deleteById(id)

    suspend fun addEvolutionPatch(version: String, label: String, prompt: String, patchJson: String) {
        db.evolveDao().insert(
            EvolutionPatchEntity(
                version = version,
                label = label,
                promptText = prompt,
                patchJson = patchJson
            )
        )
    }

    suspend fun deleteEvolutionPatch(id: Long) = db.evolveDao().deleteById(id)
    suspend fun clearEvolutionHistory() = db.evolveDao().clearAll()

    suspend fun toggleSkill(id: String, enabled: Boolean) = db.skillDao().setEnabled(id, enabled)
    suspend fun addCustomSkill(name: String, description: String, category: String) {
        val id = "custom_${System.currentTimeMillis()}"
        db.skillDao().upsert(
            SkillEntity(id = id, name = name, description = description, category = category, isEnabled = true, isCustom = true)
        )
    }

    suspend fun deleteSkill(id: String) = db.skillDao().deleteById(id)
}
