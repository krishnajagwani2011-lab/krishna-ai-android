"""MAX-JARVIS / KRISHNA AI 24/7 Cloud Backend API (FastAPI + Adapter-based 3-Tier Free Fallback).

Compatible with BOTH:
  - POST /ask      (simple chat request -> { reply, engine, model })
  - POST /v1/chat  (KRISHNA AI Android BackendGatewayProvider contract -> { plan, engine, model })
  - GET  /health   and  GET /  (health & provider config flags, never exposing secrets)

All API keys are read strictly from server-side environment variables:
  - GEMINI_API_KEY       (primary, Google AI Studio free tier / paid)
  - GROQ_API_KEY         (2nd-tier automatic backup on error/quota)
  - OPENROUTER_API_KEY   (3rd-tier free model backup on error/quota)
  - MAX_API_TOKEN        (optional Bearer auth token; strongly recommended in production)
"""

from __future__ import annotations

import hmac
import json
import os
import urllib.error
import urllib.request
from typing import Any, Protocol

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

API_VERSION = "2.0.0"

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
REQUEST_TIMEOUT_SEC = float(os.getenv("PROVIDER_TIMEOUT_SEC", "20"))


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
    attempts: list[str] = Field(default_factory=list)


class GatewayChatItem(BaseModel):
    role: str = "user"
    content: str = ""


class GatewayChatRequest(BaseModel):
    mode: str = "ASSISTANT"
    model: str | None = None
    assistantName: str = "KRISHNA AI"
    personalityHint: str = ""
    userCommand: str = Field(..., min_length=1, max_length=4000)
    activePackage: str = ""
    screenSummary: str = ""
    healthSummary: str = ""
    memoriesSummary: str = ""
    installedAppsSummary: str = ""
    chatHistory: list[GatewayChatItem] = Field(default_factory=list, max_length=16)
    stepHistory: list[str] = Field(default_factory=list, max_length=12)
    imageBase64: str | None = None
    imageMimeType: str | None = None


class ProviderAdapter(Protocol):
    name: str
    model: str

    def is_configured(self) -> bool: ...
    def generate(self, prompt: str, system_prompt: str) -> str: ...


class GeminiAdapter:
    name = "gemini"

    def __init__(self, api_key: str | None = None, model: str | None = None) -> None:
        self._api_key = api_key
        self.model = (model or DEFAULT_GEMINI_MODEL).strip()

    def _key(self) -> str:
        return (os.getenv("GEMINI_API_KEY", "") if self._api_key is None else self._api_key).strip()

    def is_configured(self) -> bool:
        return bool(self._key())

    def generate(self, prompt: str, system_prompt: str) -> str:
        from google import genai
        from google.genai import types

        client = genai.Client(api_key=self._key())
        response = client.models.generate_content(
            model=self.model,
            contents=prompt,
            config=types.GenerateContentConfig(
                system_instruction=system_prompt,
                max_output_tokens=360,
            ),
        )
        text = (getattr(response, "text", None) or "").strip()
        if not text:
            raise RuntimeError("Empty response from Gemini")
        return text


class GroqAdapter:
    name = "groq-backup"

    def __init__(self, api_key: str | None = None, model: str | None = None) -> None:
        self._api_key = api_key
        self.model = (model or DEFAULT_GROQ_MODEL).strip()

    def _key(self) -> str:
        return (os.getenv("GROQ_API_KEY", "") if self._api_key is None else self._api_key).strip()

    def is_configured(self) -> bool:
        return bool(self._key())

    def generate(self, prompt: str, system_prompt: str) -> str:
        from groq import Groq

        client = Groq(api_key=self._key(), timeout=REQUEST_TIMEOUT_SEC)
        completion = client.chat.completions.create(
            model=self.model,
            messages=[
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": prompt},
            ],
            max_tokens=360,
        )
        text = (completion.choices[0].message.content or "").strip()
        if not text:
            raise RuntimeError("Empty response from Groq")
        return text


class OpenRouterAdapter:
    name = "openrouter-free-backup"

    def __init__(self, api_key: str | None = None, model: str | None = None) -> None:
        self._api_key = api_key
        self.model = (model or DEFAULT_OPENROUTER_MODEL).strip()

    def _key(self) -> str:
        return (os.getenv("OPENROUTER_API_KEY", "") if self._api_key is None else self._api_key).strip()

    def is_configured(self) -> bool:
        return bool(self._key())

    def generate(self, prompt: str, system_prompt: str) -> str:
        payload = json.dumps(
            {
                "model": self.model,
                "messages": [
                    {"role": "system", "content": system_prompt},
                    {"role": "user", "content": prompt},
                ],
                "max_tokens": 360,
            }
        ).encode("utf-8")
        req = urllib.request.Request(
            "https://openrouter.ai/api/v1/chat/completions",
            data=payload,
            headers={
                "Authorization": f"Bearer {self._key()}",
                "Content-Type": "application/json",
                "HTTP-Referer": "https://github.com/krishnajagwani2011-lab/krishna-ai-android",
                "X-Title": "KRISHNA AI",
            },
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=REQUEST_TIMEOUT_SEC) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        text = (data["choices"][0]["message"]["content"] or "").strip()
        if not text:
            raise RuntimeError("Empty response from OpenRouter")
        return text


def verify_optional_bearer(authorization: str | None = Header(default=None)) -> None:
    expected = os.getenv("MAX_API_TOKEN", "").strip()
    if not expected:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    supplied = authorization[len("Bearer "):].strip()
    if not hmac.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="Invalid Bearer token")


def _build_default_adapters() -> list[ProviderAdapter]:
    return [GeminiAdapter(), GroqAdapter(), OpenRouterAdapter()]


def run_with_fallback(
    prompt: str,
    system_prompt: str = SYSTEM_PROMPT,
    adapters: list[ProviderAdapter] | None = None,
) -> tuple[str, str, str | None, list[str]]:
    chain = adapters if adapters is not None else _build_default_adapters()
    configured = [a for a in chain if a.is_configured()]
    if not configured:
        return (
            "Server pe GEMINI_API_KEY, GROQ_API_KEY ya OPENROUTER_API_KEY set nahi hai.",
            "none",
            None,
            ["no-provider-configured"],
        )

    attempts: list[str] = []
    errors: list[str] = []
    for adapter in configured:
        try:
            text = adapter.generate(prompt, system_prompt)
            attempts.append(f"{adapter.name}:ok")
            return text, adapter.name, adapter.model, attempts
        except urllib.error.HTTPError as exc:
            attempts.append(f"{adapter.name}:http_{exc.code}")
            errors.append(f"{adapter.name} HTTP {exc.code}")
        except Exception as exc:
            attempts.append(f"{adapter.name}:error")
            errors.append(f"{adapter.name}: {str(exc)[:140]}")

    raise HTTPException(status_code=502, detail=f"All configured providers failed: {'; '.join(errors)}")


def ask_with_fallback(
    req: ChatRequest,
    adapters: list[ProviderAdapter] | None = None,
) -> ChatResponse:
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
    reply, engine, model, attempts = run_with_fallback(context, SYSTEM_PROMPT, adapters)
    return ChatResponse(reply=reply, engine=engine, model=model, attempts=attempts)


def _health_payload() -> dict[str, Any]:
    return {
        "status": "ok",
        "message": "MAX-JARVIS / KRISHNA AI 24/7 API is LIVE!",
        "version": API_VERSION,
        "endpoints": ["/health", "/", "/ask", "/v1/chat"],
        "gemini_configured": bool(os.getenv("GEMINI_API_KEY", "").strip()),
        "groq_backup_configured": bool(os.getenv("GROQ_API_KEY", "").strip()),
        "openrouter_backup_configured": bool(os.getenv("OPENROUTER_API_KEY", "").strip()),
        "auth_enabled": bool(os.getenv("MAX_API_TOKEN", "").strip()),
    }


app = FastAPI(title="MAX-JARVIS / KRISHNA AI 24/7 API", version=API_VERSION)


@app.get("/")
def root_health() -> dict[str, Any]:
    return _health_payload()


@app.get("/health")
def health_check() -> dict[str, Any]:
    return _health_payload()


@app.post("/ask", response_model=ChatResponse, dependencies=[Depends(verify_optional_bearer)])
def ask_max(req: ChatRequest) -> ChatResponse:
    return ask_with_fallback(req)


@app.post("/v1/chat", dependencies=[Depends(verify_optional_bearer)])
def gateway_chat(req: GatewayChatRequest) -> dict[str, Any]:
    history_lines = "\n".join(f"{h.role}: {h.content[:240]}" for h in req.chatHistory[-8:])
    sys_prompt = f"{SYSTEM_PROMPT}\n{req.personalityHint}".strip()
    prompt_parts = [
        f"Assistant: {req.assistantName} | Mode: {req.mode}",
        f"Device Health: {req.healthSummary}" if req.healthSummary else "",
        f"Active App: {req.activePackage}" if req.activePackage else "",
        f"Memories:\n{req.memoriesSummary}" if req.memoriesSummary else "",
        f"Recent Chat:\n{history_lines}" if history_lines else "",
        f"User Command: {req.userCommand.strip()}",
    ]
    if req.imageBase64:
        prompt_parts.append("(Note: Image attachment was supplied; this text gateway responds without inspecting raw pixels unless vision support is enabled.)")
    prompt = "\n".join(p for p in prompt_parts if p)
    reply, engine, model, attempts = run_with_fallback(prompt, sys_prompt)
    return {
        "engine": engine,
        "model": model,
        "attempts": attempts,
        "plan": {
            "thought": f"Answered via {engine}" + (f" ({model})" if model else ""),
            "status": "done",
            "spoken_reply_hinglish": reply,
            "next_action": {
                "type": "COMPLETE",
                "targetApp": "",
                "targetText": "",
                "textInput": "",
                "direction": "down",
                "reason": f"Completed via personal server ({engine})",
                "isIrreversible": False,
            },
            "sources": [],
        },
    }
