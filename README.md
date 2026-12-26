# OmniPersona AI — Autonomous Android Voice Companion

## বাংলা ও ইংরেজি গাইড (Bengali + English Guide)

### ১. অন্তর্ভুক্ত মডিউলসমূহ (Included Modules)
- **Android Native App (`app/`)**:
  - `LiveVoiceForegroundService.kt`: ৫-স্টেট ইনফিনিট হ্যান্ডস-ফ্রি ভয়েস লুপ (`OFF → LISTENING → THINKING → SPEAKING → RESUME`), WakeLock ও পার্সিস্টেন্ট নোটিফিকেশন (`Stop` / `Mute`)।
  - `FloatingOrbOverlayService.kt`: সব অ্যাপের উপরে ভাসমান ড্র্যাগেবল নিয়ন AI অর্ভ।
  - `OmniAccessibilityService.kt`: স্ক্রিন নোড পড়া, স্ক্রল, ট্যাপ, এবং অটো-টাইপ।
  - `OmniKeyboardService.java`: গ্লোবাল AI কীবোর্ড (`InputMethodService`)।
  - `OmniCallService.kt`: `TelecomManager` কল রিসিভ/কাটা ও অটো-রিপ্লাই SMS।
  - **Voice-First Obsidian Neon Compose UI**: Home, Chat & 8 Personas, Control & File Studio (HTML/SVG/DOC/Apex/TXT/MD/JSON/CSV + WebView Live Preview), Multi-Agent & Skills Hub, এবং Self-Evolving Live Builder।
- **Python FastAPI Server (`server/main.py`)**: `/ws/live`, `/api/chat` (Gemini / Anthropic Claude / OpenRouter / Demo), `/api/voice/elevenlabs`, `/api/files/generate`, `/api/agents/orchestrate`, `/api/evolve/patch`, `/api/skills`, `/health`।
- **Web Preview (`web/omnipersona_ai.html`)**: যেকোনো ব্রাউজারে সরাসরি চালানো যায়, সাথে `⚙ API` সেটিংস মোডাল (`localStorage`)।
- **GitHub Actions CI (`.github/workflows/android-build.yml`)**: সরাসরি GitHub-এ push করলেই APK অটো-বিল্ড হবে।

### ২. অ্যাপে নিজের API Key বসানো (API Keys in App Settings)
অ্যাপের উপরের ডানদিকের **Settings** আইকনে ট্যাপ করে নিচের যেকোনো প্রোভাইডার বেছে নিতে পারবে:
1. **Gemini (API Key)** — Google AI Studio-এর `AIza...` কী ও মডেল (`gemini-2.5-flash` / `gemini-2.5-pro` / `gemini-2.0-flash`)।
2. **Gemini (Firebase)** — Firebase AI Logic (কী লাগে না; চাইলে অপশনাল fallback Gemini কী বসাতে পারবে)।
3. **OpenRouter API** — `sk-or-...` কী ও কাস্টম মডেল আইডি।
4. **Claude (API Key)** — Anthropic `sk-ant-...` কী ও মডেল (`claude-sonnet-4-20250514` ইত্যাদি)।
5. **Claude (Server Proxy)** — নিজের Python FastAPI সার্ভার URL।
6. **ElevenLabs Voice** — `xi-api-key`, Voice ID ও ভয়েস স্টাইল স্লাইডার।

> **নিরাপত্তা নোট:** API কীগুলো শুধু তোমার ফোনে লোকালি সেভ থাকে, APK-এর মধ্যে হার্ডকোড করা হয় না। কখনো পাবলিক GitHub রিপো বা শেয়ার করা APK-এ নিজের আসল API কী কমিট কোরো না।

### ৩. GitHub Actions দিয়ে APK বিল্ড করা (Build APK on GitHub)
1. প্রজেক্টটি GitHub রিপোতে Push/Sync করো (`main` বা `master` ব্রাঞ্চে)।
2. রিপোর **Actions** ট্যাবে গিয়ে **Build Android APK** ওয়ার্কফ্লো রান হতে দেখো (অথবা **Run workflow** বাটনে ক্লিক করো)।
3. ওয়ার্কফ্লো নিজে থেকেই `debug.keystore` তৈরি করে Gradle `9.3.1` দিয়ে `app-debug.apk` বিল্ড করবে।
4. (ঐচ্ছিক) Firebase AI Logic ব্যবহার করতে চাইলে রিপোর **Settings → Secrets → Actions**-এ `GOOGLE_SERVICES_JSON` নামে `app/google-services.json` যোগ করো।
5. বিল্ড শেষে **Artifacts → OmniPersona-AI-debug-apk** থেকে APK ডাউনলোড করো।

### ৪. Python ব্যাকএন্ড চালু করা (Run Python Server)
```bash
cd server
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
uvicorn main:app --host 0.0.0.0 --port 8000 --reload
```
