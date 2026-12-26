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
- **Python FastAPI Server (`server/main.py`)**: `/ws/live`, `/api/chat`, `/api/voice/elevenlabs`, `/api/files/generate`, `/api/agents/orchestrate`, `/api/evolve/patch`, `/api/skills`, `/health`।
- **Web Preview (`web/omnipersona_ai.html`)**: যেকোনো ব্রাউজারে সরাসরি চালানো যায়।

### ২. Python ব্যাকএন্ড চালু করা (Run Python Server)
```bash
cd server
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
uvicorn main:app --host 0.0.0.0 --port 8000 --reload
```

### ৩. Android পারমিশন ও সেটআপ (Grant Permissions Safely)
1. **Microphone & Notifications**: অ্যাপে প্রথমবার মাইক রিং-এ ট্যাপ করলে অনুমোদন দাও।
2. **Overlay Orb**: `Control → Overlay` ট্যাপ করে "Display over other apps" চালু করো।
3. **Accessibility Control**: `Control → Accessibility` থেকে **OmniPersona AI Screen & Control** অন করো।
4. **AI Keyboard**: `Control → Keyboard` থেকে **OmniPersona AI Keyboard** চালু করো।
5. **ElevenLabs / OpenRouter / Claude**: অ্যাপের উপরের ডানদিকের **Settings** আইকনে গিয়ে নিজস্ব API key বসাও (কীগুলো কেবল ডিভাইসে লোকালি সেভ থাকে)। Built-in **Gemini** সরাসরি **Firebase AI Logic**-এর মাধ্যমে কোনো API key ছাড়াই কাজ করে!
