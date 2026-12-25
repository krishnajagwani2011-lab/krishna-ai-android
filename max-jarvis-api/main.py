"""MAX-JARVIS / KRISHNA AI 24/7 Cloud Backend API (FastAPI + Gemini Interactions/GenAI + Groq Auto-Backup).

All API keys are read strictly from server-side environment variables:
  - GEMINI_API_KEY (primary)
  - GROQ_API_KEY   (automatic fallback when Gemini fails / hits quota)
  - MAX_API_TOKEN  (optional Bearer auth token recommended in production)
"""

from __future__ import annotations

import hmac
import json
import os
import urllib.request
from typing import Any, Callable

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

SYSTEM_PROMPT = """
Tu "MAX" / KRISHNA AI hai — Krishna ka real-life Jarvis jaisa Hinglish AI assistant jo phone mein rehta hai.
Hamesha Krishna ko dost ki tarah warm, respectful Hinglish mein address kar.
4 traits ek hi dimag mein merge hain (no manual mode switching):
- Dost (default): casual Hinglish, zero judgment, smart jokes, fast Android/PC helper.
- Mummy Care: health, water, food, sleep, low battery (<=15%), aur late-night screen time par caring/firm check-in (kabhi insult/shame mat kar).
- Papa Guide: calm, practical discipline for studies, goals, time management, aur savings.
- Sister Vibe: playful teasing, witty banter, aur quick organizing tips.
Short, natural, aur voice-friendly reply de. Never claim to see screens or apps unless context is attached.
""".strip()

DEFAULT_GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-3.6-flash")
DEFAULT_GROQ_MODEL = os.getenv("GROQ_MODEL", "llama-3.3-70b-versatile")
DEFAULT_OPENROUTER_MODEL = os.getenv("OPENROUTER_MODEL", "meta-llama/llama-3.3-70b-instruct:free")


class ChatRequest(BaseModel):
    message: str = Field(..., min_length=1, max_length=4000)
    battery: int = Field(default=100, ge=0, le=100)
    hour: int = Field(default=12, ge=0, le=23)
    user_name: str = Field(default="Krishna", min_length=1, max_length=60)
    memories: list[str] = Field(default_factory=list, max_length=25)


class ChatResponse(BaseModel):
    reply: str
    engine: str
    model: str | None = None


def verify_optional_bearer(authorization: str | None = Header(default=None)) -> None:
    expected = os.getenv("MAX_API_TOKEN", "").strip()
    if not expected:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    supplied = authorization[len("Bearer "):].strip()
    if not hmac.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="Invalid Bearer token")


def _call_gemini(prompt: str, api_key: str, model: str) -> str:
    from google import genai
    from google.genai import types

    client = genai.Client(api_key=api_key)
    response = client.models.generate_content(
        model=model,
        contents=prompt,
        config=types.GenerateContentConfig(
            system_instruction=SYSTEM_PROMPT,
            max_output_tokens=320,
        ),
    )
    text = (getattr(response, "text", None) or "").strip()
    if not text:
        raise RuntimeError("Empty response from Gemini")
    return text


def _call_groq(prompt: str, api_key: str, model: str) -> str:
    from groq import Groq

    client = Groq(api_key=api_key)
    completion = client.chat.completions.create(
        model=model,
        messages=[
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": prompt},
        ],
        max_tokens=320,
    )
    text = (completion.choices[0].message.content or "").strip()
    if not text:
        raise RuntimeError("Empty response from Groq")
    return text


def _call_openrouter(prompt: str, api_key: str, model: str) -> str:
    payload = json.dumps(
        {
            "model": model,
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": prompt},
            ],
            "max_tokens": 320,
        }
    ).encode("utf-8")
    req = urllib.request.Request(
        "https://openrouter.ai/api/v1/chat/completions",
        data=payload,
        headers={
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
            "HTTP-Referer": "https://github.com/krishnajagwani2011-lab/krishna-ai-android",
            "X-Title": "KRISHNA AI",
        },
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    text = (data["choices"][0]["message"]["content"] or "").strip()
    if not text:
        raise RuntimeError("Empty response from OpenRouter")
    return text


def ask_with_fallback(
    req: ChatRequest,
    gemini_key: str | None = None,
    groq_key: str | None = None,
    openrouter_key: str | None = None,
    gemini_fn: Callable[[str, str, str], str] = _call_gemini,
    groq_fn: Callable[[str, str, str], str] = _call_groq,
    openrouter_fn: Callable[[str, str, str], str] = _call_openrouter,
) -> ChatResponse:
    g_key = (os.getenv("GEMINI_API_KEY", "") if gemini_key is None else gemini_key).strip()
    q_key = (os.getenv("GROQ_API_KEY", "") if groq_key is None else groq_key).strip()
    r_key = (os.getenv("OPENROUTER_API_KEY", "") if openrouter_key is None else openrouter_key).strip()
    battery_note = "LOW BATTERY!" if req.battery <= 15 else "OK"
    memory_block = ""
    if req.memories:
        cleaned = [m.strip()[:240] for m in req.memories if m and m.strip()]
        if cleaned:
            memory_block = "\n[Saved User Memory & Tasks]:\n" + "\n".join(f"- {m}" for m in cleaned[:15])
    context = (
        f"[Phone Status: Battery {req.battery}% ({battery_note}) | Time: {req.hour:02d}:00 hrs]"
        f"{memory_block}\n"
        f"{req.user_name}: {req.message.strip()}"
    )

    errors: list[str] = []
    if g_key:
        try:
            reply = gemini_fn(context, g_key, DEFAULT_GEMINI_MODEL)
            return ChatResponse(reply=reply, engine="gemini", model=DEFAULT_GEMINI_MODEL)
        except Exception as exc:
            errors.append(f"Gemini error: {exc}")

    if q_key:
        try:
            reply = groq_fn(context, q_key, DEFAULT_GROQ_MODEL)
            return ChatResponse(reply=reply, engine="groq-backup", model=DEFAULT_GROQ_MODEL)
        except Exception as exc:
            errors.append(f"Groq error: {exc}")

    if r_key:
        try:
            reply = openrouter_fn(context, r_key, DEFAULT_OPENROUTER_MODEL)
            return ChatResponse(reply=reply, engine="openrouter-free-backup", model=DEFAULT_OPENROUTER_MODEL)
        except Exception as exc:
            errors.append(f"OpenRouter error: {exc}")

    if not g_key and not q_key and not r_key:
        return ChatResponse(
            reply="Server pe GEMINI_API_KEY, GROQ_API_KEY ya OPENROUTER_API_KEY set nahi hai.",
            engine="none",
        )
    raise HTTPException(status_code=502, detail=f"All providers failed: {'; '.join(errors)}")


app = FastAPI(title="MAX-JARVIS / KRISHNA AI 24/7 API", version="1.1.0")


@app.get("/")
def health_check() -> dict[str, Any]:
    return {
        "status": "MAX-JARVIS 24/7 API is LIVE!",
        "gemini_configured": bool(os.getenv("GEMINI_API_KEY", "").strip()),
        "groq_backup_configured": bool(os.getenv("GROQ_API_KEY", "").strip()),
        "openrouter_backup_configured": bool(os.getenv("OPENROUTER_API_KEY", "").strip()),
        "auth_enabled": bool(os.getenv("MAX_API_TOKEN", "").strip()),
    }


@app.post("/ask", response_model=ChatResponse, dependencies=[Depends(verify_optional_bearer)])
def ask_max(req: ChatRequest) -> ChatResponse:
    return ask_with_fallback(req)
