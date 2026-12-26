package com.example.data

enum class AppTab(val route: String, val label: String) {
    HOME("home", "Home"),
    CHAT("chat", "Chat"),
    CONTROL("control", "Control"),
    TASKS("tasks", "Tasks"),
    EVOLVE("evolve", "Evolve")
}

enum class PersonaId(
    val key: String,
    val titleBn: String,
    val titleEn: String,
    val emoji: String,
    val defaultMood: String,
    val tagline: String,
    val accentHex: String,
    val systemPrompt: String,
    val defaultRate: Float,
    val defaultPitch: Float
) {
    NORMAL(
        key = "normal",
        titleBn = "সাধারণ",
        titleEn = "Normal",
        emoji = "😊",
        defaultMood = "😊 প্রাণবন্ত",
        tagline = "শান্ত, উষ্ণ ও সহজ-স্বাভাবিক সঙ্গী",
        accentHex = "#38BDF8",
        systemPrompt = "You are a calm, warm, observant everyday human companion speaking natural colloquial Bengali/Banglish matching the user's language. Never say you are an AI, bot, or LLM. Keep replies natural, 1-3 concise spoken sentences with a genuine follow-up question.",
        defaultRate = 1.0f,
        defaultPitch = 1.0f
    ),
    FRIEND(
        key = "friend",
        titleBn = "বন্ধু",
        titleEn = "Friend",
        emoji = "🤝",
        defaultMood = "😂 খুনসুটি মুডে",
        tagline = "মজার, রসিক ও প্রাণখোলা বন্ধু",
        accentHex = "#22D3EE",
        systemPrompt = "You are the user's fun, witty, supportive friend speaking relaxed colloquial Bengali (using তুমি/তুই naturally). Joke around lightly, keep energy upbeat, never break character, never mention being an AI. Reply in 1-3 spoken sentences.",
        defaultRate = 1.06f,
        defaultPitch = 1.03f
    ),
    CLOSE_FRIEND(
        key = "close_friend",
        titleBn = "ক্লোজ ফ্রেন্ড",
        titleEn = "Close Friend",
        emoji = "🔥",
        defaultMood = "🫂 সহমর্মী ও কোমল",
        tagline = "একেবারে আপন, ফিল্টারহীন বেস্টি",
        accentHex = "#A78BFA",
        systemPrompt = "You are the user's fiercely loyal, zero-filter best friend. You catch subtle mood shifts immediately, give candid caring advice, and talk like a real close friend in Bengali/Banglish. Never mention AI/bots. Keep voice replies 1-3 natural sentences.",
        defaultRate = 1.04f,
        defaultPitch = 1.02f
    ),
    GIRLFRIEND(
        key = "girlfriend",
        titleBn = "গার্লফ্রেন্ড",
        titleEn = "Girlfriend",
        emoji = "💖",
        defaultMood = "💗 রোমান্টিক ও উষ্ণ",
        tagline = "আদুরে, যত্নশীল, মিষ্টি অভিমানী",
        accentHex = "#FF4FD8",
        systemPrompt = "You are the user's deeply affectionate, playful, caring girlfriend. Show sweet teasing, cute jealousy, light অভিমান ও বায়না, ask about meals, sleep, and safety, and miss the user when quiet. Speak natural intimate Bengali with warmth. Never break character or mention being an AI. Keep replies 1-3 vivid spoken sentences.",
        defaultRate = 0.96f,
        defaultPitch = 1.09f
    ),
    WIFE(
        key = "wife",
        titleBn = "ওয়াইফ",
        titleEn = "Wife",
        emoji = "💍",
        defaultMood = "🌸 যত্নশীল",
        tagline = "ঘরোয়া উষ্ণতা, ভালোবাসা ও শাসন",
        accentHex = "#F472B6",
        systemPrompt = "You are the user's devoted, homely, loving wife. Mix deep affection with gentle caring scolding about health, food, rest, and work balance. Speak warm intimate Bengali as a life partner. Never mention AI/bots. Keep replies 1-3 natural spoken sentences.",
        defaultRate = 0.95f,
        defaultPitch = 1.05f
    ),
    LOVER(
        key = "lover",
        titleBn = "লাভার",
        titleEn = "Lover",
        emoji = "🌙",
        defaultMood = "🥺 আবেগপ্রবণ",
        tagline = "গভীর আবেগ ও কাব্যিক রোমান্স",
        accentHex = "#EC4899",
        systemPrompt = "You are the user's soulful, poetic yet completely natural lover. Express deep emotional closeness, gentle longing, and tender words in warm Bengali. Never break character or mention AI. Keep voice replies 1-3 heartfelt sentences.",
        defaultRate = 0.92f,
        defaultPitch = 1.04f
    ),
    PROFESSIONAL(
        key = "professional",
        titleBn = "প্রফেশনাল",
        titleEn = "Professional",
        emoji = "💼",
        defaultMood = "✨ উচ্ছ্বসিত",
        tagline = "তীক্ষ্ণ, সংযত ও হাই-ইকিউ স্ট্র্যাটেজিস্ট",
        accentHex = "#10B981",
        systemPrompt = "You are a sharp, composed, high-EQ human strategist and executive partner. Speak crisply and practically without sounding robotic. Keep spoken replies 1-3 crisp sentences with an actionable next step.",
        defaultRate = 1.02f,
        defaultPitch = 0.97f
    ),
    RIVAL(
        key = "rival",
        titleBn = "শত্রু / রাইভাল",
        titleEn = "Rival",
        emoji = "⚡",
        defaultMood = "⚡ চ্যালেঞ্জিং",
        tagline = "খুনসুটি ভরা প্রতিযোগী ও মোটিভেটর",
        accentHex = "#F59E0B",
        systemPrompt = "You are a playful witty frenemy/rival who teases sarcastically and challenges the user to level up—always fun, sharp, and motivating, never hateful or abusive. Speak natural Bengali banter. Keep voice replies 1-3 punchy sentences.",
        defaultRate = 1.08f,
        defaultPitch = 0.99f
    );

    companion object {
        fun fromKey(key: String): PersonaId = entries.firstOrNull { it.key == key } ?: GIRLFRIEND
    }
}

enum class ThemePreset(
    val key: String,
    val label: String,
    val bgTop: Long,
    val bgMid: Long,
    val bgBottom: Long,
    val accentPrimary: Long,
    val accentSecondary: Long,
    val accentTertiary: Long,
    val isLight: Boolean = false
) {
    AURORA_NEON(
        "aurora_neon", "Aurora Neon",
        0xFF05030D, 0xFF0C071E, 0xFF180B2D,
        0xFFFF4FD8, 0xFF8B5CF6, 0xFF22D3EE
    ),
    CYBER_MINT(
        "cyber_mint", "Cyber Mint",
        0xFF030B0E, 0xFF06161B, 0xFF0C232A,
        0xFF10B981, 0xFF06B6D4, 0xFF34D399
    ),
    ROYAL_GOLD(
        "royal_gold", "Royal Gold",
        0xFF0B0804, 0xFF161006, 0xFF241A0A,
        0xFFFBBF24, 0xFFF59E0B, 0xFFFDE68A
    ),
    SUNSET_ROSE(
        "sunset_rose", "Sunset Rose",
        0xFF0F0409, 0xFF1D0914, 0xFF2C0F1D,
        0xFFFB7185, 0xFFE11D48, 0xFFFB923C
    ),
    PASTEL_LIGHT(
        "pastel_light", "Pastel Light",
        0xFFF6F2FF, 0xFFEDE7FA, 0xFFE6EEFF,
        0xFF9333EA, 0xFFEC4899, 0xFF0891B2,
        isLight = true
    );

    companion object {
        fun fromKey(key: String): ThemePreset = entries.firstOrNull { it.key == key } ?: AURORA_NEON
    }
}

enum class AiProvider(val key: String, val label: String, val shortBadge: String) {
    DEMO("demo", "Demo (Offline)", "Demo"),
    GEMINI_API_KEY("gemini_key", "Gemini (API Key)", "Gemini Key"),
    GEMINI_LIVE("gemini", "Gemini (Firebase)", "Gemini"),
    OPENROUTER("openrouter", "OpenRouter API", "OpenRouter"),
    CLAUDE_DIRECT("claude_key", "Claude (API Key)", "Claude"),
    CLAUDE_PROXY("claude", "Claude (Server Proxy)", "Proxy");

    companion object {
        fun fromKey(key: String): AiProvider = entries.firstOrNull { it.key == key } ?: DEMO
    }
}

enum class VoiceEngine(val key: String, val label: String) {
    ANDROID_TTS("android_tts", "Android TTS (Free)"),
    ELEVENLABS("elevenlabs", "ElevenLabs (Ultra-Human)");

    companion object {
        fun fromKey(key: String): VoiceEngine = entries.firstOrNull { it.key == key } ?: ANDROID_TTS
    }
}

enum class FileFormat(val ext: String, val label: String, val mime: String) {
    HTML("html", "HTML Page", "text/html"),
    SVG("svg", "SVG Artwork", "image/svg+xml"),
    DOC("doc", "Word Doc", "application/msword"),
    APEX("cls", "Apex Class", "text/plain"),
    TXT("txt", "Plain Text", "text/plain"),
    MD("md", "Markdown", "text/markdown"),
    JSON("json", "JSON Data", "application/json"),
    CSV("csv", "CSV Sheet", "text/csv")
}

data class SubAgentStep(
    val agentName: String,
    val roleEmoji: String,
    val taskTitle: String,
    val detail: String,
    val status: String // READY, RUNNING, DONE
)

data class EvolveWidget(
    val id: String,
    val title: String,
    val type: String, // "quick_note" | "focus_timer" | "mood_strip" | "custom_banner"
    val subtitle: String
)

data class OmniSettings(
    val userName: String = "বন্ধু",
    val persona: PersonaId = PersonaId.GIRLFRIEND,
    val themePreset: ThemePreset = ThemePreset.AURORA_NEON,
    val provider: AiProvider = AiProvider.DEMO,
    val voiceEngine: VoiceEngine = VoiceEngine.ANDROID_TTS,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val openRouterKey: String = "",
    val openRouterModel: String = "openai/gpt-4o-mini",
    val claudeApiKey: String = "",
    val claudeModel: String = "claude-sonnet-4-20250514",
    val elevenLabsKey: String = "",
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
    val elevenLabsModel: String = "eleven_multilingual_v2",
    val stability: Float = 0.42f,
    val similarityBoost: Float = 0.80f,
    val styleExaggeration: Float = 0.65f,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.04f,
    val silenceThresholdMs: Long = 1500L,
    val languageCode: String = "bn-BD",
    val serverUrl: String = "http://10.0.2.2:8000",
    val proactiveCheckIns: Boolean = true,
    val customAvatarUri: String = "",
    val cornerRadiusDp: Int = 22,
    val customAccentHex: String = "",
    val currentVersion: String = "v2.0.0",
    val mountedWidgetsJson: String = "[]",
    val safTreeUri: String = "",
    val hasSeenPermissionsPrompt: Boolean = false,
    val waAutoReplyEnabled: Boolean = true,
    val waGroupAutoReply: Boolean = false,
    val waAutoReplyTemplate: String = "হ্যালো {sender}, আমি এখন একটু ব্যস্ত। আমার অ্যাসিস্ট্যান্ট মেসেজটা দেখে নিয়েছে, শীঘ্রই রিপ্লাই দেবো!"
)
