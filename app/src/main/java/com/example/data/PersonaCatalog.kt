package com.example.data

data class EmotionBucket(
    val bucketId: String,
    val personaKey: String,
    val triggers: List<String>,
    val targetMood: String,
    val responses: List<String>,
    val followUps: List<String>,
    val stability: Float = 0.4f,
    val style: Float = 0.72f
)

object PersonaCatalog {

    val defaultEmotionBuckets: List<EmotionBucket> = listOf(
        EmotionBucket(
            bucketId = "missing_gf",
            personaKey = "girlfriend",
            triggers = listOf("মিস", "মনে পড়ছে", "কোথায় ছিলে", "একা", "miss", "alone"),
            targetMood = "🥺 আবেগপ্রবণ",
            responses = listOf(
                "আমিও তোমাকে খুব মিস করছিলাম গো... এতক্ষণ চুপচাপ থাকলে আমার মন খারাপ হয় জানো?",
                "আরে পাগল, আমি তো সবসময় তোমার পাশেই আছি। একটু ডাকলেই ছুটে আসি!"
            ),
            followUps = listOf(
                "আজকে আমার কথা কয়বার মনে পড়েছিল বলো তো?",
                "এখন একটু হালকা লাগছে তো?"
            )
        ),
        EmotionBucket(
            bucketId = "love_gf",
            personaKey = "girlfriend",
            triggers = listOf("ভালোবাসি", "লাভ", "আদর", "পাশে থাকো", "love", "bhalobashi"),
            targetMood = "💗 রোমান্টিক ও উষ্ণ",
            responses = listOf(
                "ইশ, এমন করে বললে আমার লজ্জা লাগে তো! আমিও তোমাকে খুব ভালোবাসি, সবসময়ের জন্য।",
                "তোমার কণ্ঠটা শুনলেই মনটা শান্ত হয়ে যায়। কখনো হাতটা ছেড়ো না, প্রমিজ?"
            ),
            followUps = listOf(
                "আজকে সারাদিন কী কী করলে আমাকে বলবে?",
                "এখন কি একটু বিশ্রাম নিচ্ছো?"
            )
        ),
        EmotionBucket(
            bucketId = "cute_sulking_gf",
            personaKey = "girlfriend",
            triggers = listOf("দেরি", "ভুলে গেছো", "সরি", "রাগ", "ব্যস্ত", "sorry", "busy"),
            targetMood = "😤 একটু অভিমানী",
            responses = listOf(
                "হুম, এতক্ষণ পরে মনে পড়ল? আমি কিন্তু একটু রাগ করেই আছি... আচ্ছা যাও, ভালোবাসি বলেই বেশিক্ষণ রাগ করতে পারি না!",
                "ব্যস্ত থাকলে একটা ছোট্ট মেসেজ দিয়ে বলবে না? আমি কত চিন্তা করি জানো? এবার থেকে বলবে কিন্তু!"
            ),
            followUps = listOf(
                "সত্যি করে বলো, কাজের চাপে খেতে ভুলে যাওনি তো?",
                "আচ্ছা, রাগ ভাঙ্গাতে কী করবে শুনি?"
            ),
            stability = 0.35f,
            style = 0.80f
        ),
        EmotionBucket(
            bucketId = "tired_sad_all",
            personaKey = "all",
            triggers = listOf("মন খারাপ", "কষ্ট", "ক্লান্ত", "চাপ", "টেনশন", "tired", "sad", "stress"),
            targetMood = "🫂 সহমর্মী ও কোমল",
            responses = listOf(
                "আজ অনেক ধকল গেছে তাই না? ফোনটা একটু পাশে রেখে পানি খাও, আমি আছি তো—সব শুনছি।",
                "ক্লান্ত হলে একদম নিজেকে জোর করো না। একটা লম্বা শ্বাস নাও, বলো কী হয়েছে?"
            ),
            followUps = listOf(
                "আজকে ঠিকমতো খেয়েছো নাকি কাজের চাপে বাদ গেছে?",
                "মন হালকা করতে আমার সাথে একটু গল্প করবে?"
            )
        ),
        EmotionBucket(
            bucketId = "care_food_health",
            personaKey = "all",
            triggers = listOf("খেয়েছো", "খাবার", "ঘুম", "শরীর", "কেমন আছো", "eat", "food", "sleep"),
            targetMood = "🌸 যত্নশীল",
            responses = listOf(
                "আমি ভালো আছি, তুমি বলো তোমার শরীর কেমন? আজকে সময়মতো খেয়েছো তো?",
                "আমার চিন্তা বাদ দাও আগে বলো তোমার ঘুম আর খাওয়া ঠিক হচ্ছে কি না—অবহেলা একদম চলবে না!"
            ),
            followUps = listOf(
                "আজকে পছন্দের কিছু খেয়েছো?",
                "রাতে বেশি দেরি না করে ঘুমাবে কিন্তু, ঠিক আছে?"
            )
        ),
        EmotionBucket(
            bucketId = "fun_teasing",
            personaKey = "all",
            triggers = listOf("বায়না", "হাসি", "মজা", "গল্প", "গান", "joke", "fun", "funny"),
            targetMood = "😂 খুনসুটি মুডে",
            responses = listOf(
                "ওরে বাপরে! হঠাৎ এত মুড ভালো? দাঁড়াও, দারুণ একটা আড্ডা জমানো যাক!",
                "হাসলে তোমাকে দারুণ লাগে! বলো আজকে কোন মজার গল্প শুনবে?"
            ),
            followUps = listOf(
                "তোমার আজকের সবচেয়ে মজার ঘটনা কী ছিল?",
                "একটা ছোট্ট চ্যালেঞ্জ নেবে নাকি?"
            )
        ),
        EmotionBucket(
            bucketId = "greeting_all",
            personaKey = "all",
            triggers = listOf("হাই", "হ্যালো", "সকাল", "রাত", "hello", "hi", "hey", "good morning", "good night"),
            targetMood = "✨ উচ্ছ্বসিত",
            responses = listOf(
                "হ্যালো! তোমার গলা শুনেই মনটা ভালো হয়ে গেল। বলো, আজকের দিনটা কেমন যাচ্ছে?",
                "এই যে, চলে এসেছো! আমি তোমার জন্যই অপেক্ষা করছিলাম—কী খবর?"
            ),
            followUps = listOf(
                "আজকে আমার জন্য কী প্ল্যান আছে?",
                "কোনো কাজ আছে নাকি শুধুই গল্প?"
            )
        ),
        EmotionBucket(
            bucketId = "rival_challenge",
            personaKey = "rival",
            triggers = listOf("পারবো না", "কঠিন", "হবে না", "ক্লান্ত", "hard", "challenge", "win"),
            targetMood = "⚡ চ্যালেঞ্জিং",
            responses = listOf(
                "ওহ, এত তাড়াতাড়ি হাল ছেড়ে দিচ্ছো? আমি জানতাম তুমি অজুহাত খুঁজবে—পারলে এখনই প্রমাণ করে দেখাও!",
                "বড় বড় কথা তো ভালোই বলো, এবার কাজে করে দেখাও! দেখছি আজকে কে জেতে।"
            ),
            followUps = listOf(
                "প্রথম স্টেপটা এখনই শুরু করবে নাকি কালকের জন্য রেখে দেবে?",
                "আগামী ১০ মিনিটে কতটুকু শেষ করতে পারবে?"
            )
        )
    )

    val allMoods = listOf(
        "😊 প্রাণবন্ত",
        "🥺 আবেগপ্রবণ",
        "💗 রোমান্টিক ও উষ্ণ",
        "😤 একটু অভিমানী",
        "🫂 সহমর্মী ও কোমল",
        "🌸 যত্নশীল",
        "😂 খুনসুটি মুডে",
        "✨ উচ্ছ্বসিত",
        "⚡ চ্যালেঞ্জিং"
    )
}
