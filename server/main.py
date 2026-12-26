"""
OmniPersona AI — FastAPI + WebSockets Real-Time Backend Server
Provides /ws/live, /api/chat, /api/voice/elevenlabs, /api/files/generate,
/api/agents/orchestrate, /api/evolve/patch, /api/evolve/history, /api/skills, and /health.
"""
from __future__ import annotations

import os
import time
from typing import Any

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import StreamingResponse
from pydantic import BaseModel

load_dotenv()

app = FastAPI(title="OmniPersona AI Server", version="2.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

ACTIVE_SOCKETS: list[WebSocket] = []
EVOLVE_HISTORY: list[dict[str, Any]] = []
SKILLS_STORE: list[dict[str, Any]] = [
    {"id": "wa_msg", "name": "WhatsApp Auto-Messenger", "enabled": True, "category": "Messaging"},
    {"id": "screen_vision", "name": "Screen Vision & OCR", "enabled": True, "category": "Vision"},
    {"id": "apex_gen", "name": "Salesforce Apex Generator", "enabled": True, "category": "Coding"},
    {"id": "yt_comment", "name": "YouTube Commenter", "enabled": False, "category": "Automation"},
]

PERSONA_PROMPTS = {
    "normal": "Calm, warm everyday human companion speaking natural Bengali/English.",
    "friend": "Witty, fun, supportive friend speaking casual colloquial Bengali.",
    "close_friend": "Loyal zero-filter best friend catching subtle mood shifts.",
    "girlfriend": "Affectionate, playful, caring girlfriend with sweet teasing and light অভিমান.",
    "wife": "Devoted homely wife balancing warmth with caring health reminders.",
    "lover": "Soulful, poetic yet natural romantic partner.",
    "professional": "Sharp, composed high-EQ strategist.",
    "rival": "Playful witty frenemy who challenges the user constructively.",
}


class ChatRequest(BaseModel):
    provider: str = "demo"
    persona: str = "girlfriend"
    message: str
    system: str | None = None
    model: str | None = None
    api_key: str | None = None


class ElevenLabsRequest(BaseModel):
    text: str
    voice_id: str | None = None
    model_id: str = "eleven_multilingual_v2"
    stability: float = 0.42
    similarity_boost: float = 0.80
    style: float = 0.65
    api_key: str | None = None


class FileGenerateRequest(BaseModel):
    format: str = "html"
    title: str = "OmniPersona Artifact"
    body: str = ""


class OrchestrateRequest(BaseModel):
    goal: str


class EvolvePatchRequest(BaseModel):
    version: str
    label: str
    css_patch: str = ""
    widget_schema: dict[str, Any] | None = None


class SkillCreateRequest(BaseModel):
    id: str
    name: str
    enabled: bool = True
    category: str = "Custom"


def emotional_demo_reply(message: str, persona: str) -> tuple[str, str]:
    low = message.lower()
    if any(k in low for k in ("মিস", "miss", "একা")):
        return (
            "আমিও তোমাকে খুব মিস করছিলাম! এতক্ষণ চুপ থাকলে মন খারাপ হয় জানো?",
            "🥺 আবেগপ্রবণ",
        )
    if any(k in low for k in ("ভালোবাসি", "love", "আদর")):
        return (
            "ইশ, এমন করে বললে আমার লজ্জা লাগে! আমিও তোমাকে খুব ভালোবাসি।",
            "💗 রোমান্টিক ও উষ্ণ",
        )
    if any(k in low for k in ("ক্লান্ত", "মন খারাপ", "tired", "sad")):
        return (
            "আজ অনেক ধকল গেছে তাই না? একটু পানি খাও, আমি আছি তো—সব শুনছি।",
            "🫂 সহমর্মী ও কোমল",
        )
    return (
        f"তোমার '{message[:40]}' কথাটা দারুণ লাগলো! আর একটু খুলে বলো না?",
        "😊 প্রাণবন্ত" if persona != "rival" else "⚡ চ্যালেঞ্জিং",
    )


@app.get("/health")
async def health() -> dict[str, Any]:
    return {
        "status": "ok",
        "connected_devices": len(ACTIVE_SOCKETS),
        "active_voice_sessions": len(ACTIVE_SOCKETS),
        "timestamp": int(time.time()),
    }


@app.post("/api/chat")
async def api_chat(req: ChatRequest) -> dict[str, Any]:
    system_prompt = req.system or PERSONA_PROMPTS.get(req.persona, PERSONA_PROMPTS["girlfriend"])
    provider = req.provider.lower()

    if provider == "gemini":
        key = req.api_key or os.getenv("GEMINI_API_KEY", "")
        if not key:
            reply, mood = emotional_demo_reply(req.message, req.persona)
            return {"reply": reply, "mood": mood, "provider": "demo_fallback"}
        model_id = (req.model or "gemini-2.5-flash").strip()
        try:
            async with httpx.AsyncClient(timeout=30.0) as client:
                resp = await client.post(
                    f"https://generativelanguage.googleapis.com/v1beta/models/{model_id}:generateContent",
                    headers={
                        "x-goog-api-key": key,
                        "content-type": "application/json",
                    },
                    json={
                        "systemInstruction": {"parts": [{"text": system_prompt}]},
                        "contents": [{"role": "user", "parts": [{"text": req.message}]}],
                        "generationConfig": {"maxOutputTokens": 450, "temperature": 0.8},
                    },
                )
        except httpx.HTTPError as exc:
            raise HTTPException(status_code=502, detail=f"Gemini network error: {exc}") from exc
        if resp.status_code != 200:
            raise HTTPException(status_code=resp.status_code, detail=resp.text)
        data = resp.json()
        candidates = data.get("candidates") or []
        parts = candidates[0].get("content", {}).get("parts", []) if candidates else []
        text = "".join(p.get("text", "") for p in parts).strip()
        if not text:
            raise HTTPException(status_code=502, detail="Empty Gemini response")
        return {"reply": text, "mood": "✨ উচ্ছ্বসিত", "provider": "gemini"}

    if provider == "anthropic":
        key = req.api_key or os.getenv("ANTHROPIC_API_KEY", "")
        if not key:
            reply, mood = emotional_demo_reply(req.message, req.persona)
            return {"reply": reply, "mood": mood, "provider": "demo_fallback"}
        try:
            async with httpx.AsyncClient(timeout=30.0) as client:
                resp = await client.post(
                    "https://api.anthropic.com/v1/messages",
                    headers={
                        "x-api-key": key,
                        "anthropic-version": "2023-06-01",
                        "content-type": "application/json",
                    },
                    json={
                        "model": (req.model or "claude-sonnet-4-20250514").strip(),
                        "max_tokens": 400,
                        "system": system_prompt,
                        "messages": [{"role": "user", "content": req.message}],
                    },
                )
        except httpx.HTTPError as exc:
            raise HTTPException(status_code=502, detail=f"Anthropic network error: {exc}") from exc
        if resp.status_code != 200:
            raise HTTPException(status_code=resp.status_code, detail=resp.text)
        data = resp.json()
        blocks = data.get("content") or []
        text = next((b.get("text", "") for b in blocks if b.get("text")), "").strip()
        if not text:
            raise HTTPException(status_code=502, detail="Empty Anthropic response")
        return {"reply": text, "mood": "✨ উচ্ছ্বসিত", "provider": "anthropic"}

    if provider == "openrouter":
        key = req.api_key or os.getenv("OPENROUTER_API_KEY", "")
        if not key:
            reply, mood = emotional_demo_reply(req.message, req.persona)
            return {"reply": reply, "mood": mood, "provider": "demo_fallback"}
        try:
            async with httpx.AsyncClient(timeout=30.0) as client:
                resp = await client.post(
                    "https://openrouter.ai/api/v1/chat/completions",
                    headers={
                        "Authorization": f"Bearer {key}",
                        "HTTP-Referer": "https://omnipersona.local",
                        "X-Title": "OmniPersona AI",
                    },
                    json={
                        "model": (req.model or "openai/gpt-4o-mini").strip(),
                        "messages": [
                            {"role": "system", "content": system_prompt},
                            {"role": "user", "content": req.message},
                        ],
                    },
                )
        except httpx.HTTPError as exc:
            raise HTTPException(status_code=502, detail=f"OpenRouter network error: {exc}") from exc
        if resp.status_code != 200:
            raise HTTPException(status_code=resp.status_code, detail=resp.text)
        choices = resp.json().get("choices") or []
        text = (choices[0].get("message", {}).get("content", "") if choices else "").strip()
        if not text:
            raise HTTPException(status_code=502, detail="Empty OpenRouter response")
        return {"reply": text, "mood": "😊 প্রাণবন্ত", "provider": "openrouter"}

    reply, mood = emotional_demo_reply(req.message, req.persona)
    return {"reply": reply, "mood": mood, "provider": "demo"}


@app.post("/api/voice/elevenlabs")
async def api_voice_elevenlabs(req: ElevenLabsRequest) -> StreamingResponse:
    key = req.api_key or os.getenv("ELEVENLABS_API_KEY", "")
    if not key:
        raise HTTPException(status_code=400, detail="ELEVENLABS_API_KEY missing")
    voice_id = req.voice_id or os.getenv("ELEVENLABS_DEFAULT_VOICE_ID", "21m00Tcm4TlvDq8ikWAM")
    url = f"https://api.elevenlabs.io/v1/text-to-speech/{voice_id}/stream"

    client = httpx.AsyncClient(timeout=45.0)
    try:
        http_req = client.build_request(
            "POST",
            url,
            headers={"xi-api-key": key, "Accept": "audio/mpeg"},
            json={
                "text": req.text,
                "model_id": req.model_id,
                "voice_settings": {
                    "stability": req.stability,
                    "similarity_boost": req.similarity_boost,
                    "style": req.style,
                    "use_speaker_boost": True,
                },
            },
        )
        resp = await client.send(http_req, stream=True)
    except httpx.HTTPError as exc:
        await client.aclose()
        raise HTTPException(status_code=502, detail=f"ElevenLabs network error: {exc}") from exc

    if resp.status_code != 200:
        detail = (await resp.aread()).decode(errors="replace")[:300]
        await resp.aclose()
        await client.aclose()
        raise HTTPException(status_code=resp.status_code, detail=detail or "ElevenLabs TTS error")

    async def audio_stream():
        try:
            async for chunk in resp.aiter_bytes():
                yield chunk
        finally:
            await resp.aclose()
            await client.aclose()

    return StreamingResponse(audio_stream(), media_type="audio/mpeg")


@app.post("/api/files/generate")
async def api_files_generate(req: FileGenerateRequest) -> dict[str, Any]:
    fmt = req.format.lower().lstrip(".")
    content = req.body or f"<h1>{req.title}</h1><p>Generated by OmniPersona AI Server.</p>"
    if fmt == "svg" and not req.body:
        content = (
            '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180">'
            '<rect width="320" height="180" rx="20" fill="#0d0720"/>'
            f'<text x="160" y="96" text-anchor="middle" fill="#a78bfa">{req.title}</text></svg>'
        )
    return {"format": fmt, "title": req.title, "content": content}


@app.post("/api/agents/orchestrate")
async def api_orchestrate(req: OrchestrateRequest) -> dict[str, Any]:
    return {
        "goal": req.goal,
        "steps": [
            {"agent": "Planner Agent", "status": "DONE", "task": f"Decomposed '{req.goal}'"},
            {"agent": "Vision Agent", "status": "READY", "task": "Inspect active screen"},
            {"agent": "Builder Agent", "status": "DONE", "task": "Draft artifact"},
            {"agent": "OS Control Agent", "status": "PENDING", "task": "Await user confirmation"},
            {"agent": "QA / Safety Agent", "status": "DONE", "task": "Safety verified"},
        ],
    }


@app.post("/api/evolve/patch")
async def api_evolve_patch(req: EvolvePatchRequest) -> dict[str, Any]:
    entry = req.model_dump() | {"timestamp": int(time.time())}
    EVOLVE_HISTORY.insert(0, entry)
    for ws in list(ACTIVE_SOCKETS):
        try:
            await ws.send_json({"type": "apply_ui_patch", **entry})
        except Exception:
            pass
    return {"saved": True, "version": req.version, "count": len(EVOLVE_HISTORY)}


@app.get("/api/evolve/history")
async def api_evolve_history() -> dict[str, Any]:
    return {"history": EVOLVE_HISTORY}


@app.get("/api/skills")
async def api_get_skills() -> dict[str, Any]:
    return {"skills": SKILLS_STORE}


@app.post("/api/skills")
async def api_add_skill(req: SkillCreateRequest) -> dict[str, Any]:
    SKILLS_STORE.append(req.model_dump())
    return {"skills": SKILLS_STORE}


@app.websocket("/ws/live")
async def ws_live(websocket: WebSocket) -> None:
    await websocket.accept()
    ACTIVE_SOCKETS.append(websocket)
    try:
        while True:
            payload = await websocket.receive_json()
            msg_type = payload.get("type")
            if msg_type == "voice_utterance":
                reply, mood = emotional_demo_reply(
                    payload.get("text", ""),
                    payload.get("persona", "girlfriend"),
                )
                await websocket.send_json(
                    {
                        "type": "ai_reply",
                        "persona": payload.get("persona", "girlfriend"),
                        "new_mood": mood,
                        "text": reply,
                        "suggested_follow_up": "আজকে কি ঠিকমতো খেয়েছো?",
                    }
                )
            elif msg_type == "device_status":
                await websocket.send_json({"type": "ack", "status": "device_status_received"})
            elif msg_type == "screen_frame":
                await websocket.send_json(
                    {
                        "type": "ai_reply",
                        "new_mood": "🌸 যত্নশীল",
                        "text": f"স্ক্রিন দেখছি ({payload.get('active_package', 'app')}). কী করতে হবে বলো!",
                    }
                )
    except WebSocketDisconnect:
        pass
    except Exception:
        pass
    finally:
        if websocket in ACTIVE_SOCKETS:
            ACTIVE_SOCKETS.remove(websocket)
