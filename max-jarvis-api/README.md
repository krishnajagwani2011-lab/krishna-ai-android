# max-jarvis-api — Personal FastAPI Server (v2.0.0)

Fully compatible with **KRISHNA AI ULTRA Android Secure Backend Gateway** (`BackendGatewayProvider.kt` and `MaxBrainClient.kt`).
Uses modular **Provider Adapters** with error-based 3-tier automatic fallback:
1. **`GeminiAdapter`** (`google-genai` SDK, default `gemini-3.6-flash`)
2. **`GroqAdapter`** (default `llama-3.3-70b-versatile`)
3. **`OpenRouterAdapter`** (default `meta-llama/llama-3.3-70b-instruct:free`, stdlib `urllib`)

> **Security:** Never hardcode API keys in the APK or commit `.env` files to GitHub. Set keys strictly as server environment variables. Always enable `MAX_API_TOKEN` in production.

## Environment Variables
| Variable | Required | Purpose |
|---|---|---|
| `GEMINI_API_KEY` | Recommended (at least 1 key) | Primary Gemini provider (`aistudio.google.com/apikey`) |
| `GROQ_API_KEY` | Optional | 2nd-tier backup on Gemini error/quota (`console.groq.com/keys`) |
| `OPENROUTER_API_KEY` | Optional | 3rd-tier free model backup (`openrouter.ai/keys`) |
| `MAX_API_TOKEN` | Recommended | Bearer token checked in constant time on `/ask` & `/v1/chat` |
| `GEMINI_MODEL` | Optional | Override default `gemini-3.6-flash` |
| `GROQ_MODEL` | Optional | Override default `llama-3.3-70b-versatile` |
| `OPENROUTER_MODEL` | Optional | Override default `meta-llama/llama-3.3-70b-instruct:free` |
| `PROVIDER_TIMEOUT_SEC` | Optional | Provider request timeout in seconds (default `20`) |

## Endpoints
- `GET /health` & `GET /` — Returns `{ status, version, endpoints, gemini_configured, groq_backup_configured, openrouter_backup_configured, auth_enabled }` (never leaks keys).
- `POST /ask` — `{ "message": "...", "battery": 85, "hour": 22, "user_name": "Krishna", "memories": ["..."] }` → `{ "reply": "...", "engine": "gemini|groq-backup|openrouter-free-backup|none", "model": "...", "attempts": [...] }`.
- `POST /v1/chat` — Exact contract expected by `BackendGatewayProvider.kt` → `{ "plan": { "thought", "status": "done", "spoken_reply_hinglish", "next_action": { "type": "COMPLETE", ... } }, "engine", "model", "attempts" }`.

## Run Locally & Test
```bash
cd max-jarvis-api
cp .env.example .env  # fill keys locally, never commit
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
set -a && . ./.env && set +a
uvicorn main:app --host 0.0.0.0 --port 8080
```
Unit tests:
```bash
python3 -m unittest max-jarvis-api/test_main.py -v
```

## Deploy (Render / Railway / Cloud Run)
Uses `Procfile`: `uvicorn main:app --host 0.0.0.0 --port ${PORT:-8080}`.
After deploying, open **KRISHNA AI → More → Settings → Secure Backend Gateway**, paste your `https://...` URL + `MAX_API_TOKEN`, tap **Save**, and press **Test** (verifies `/health` and reports which fallback engines are active!).

## Honest Notes
- Not auto-deployed to Cloud Run / Render (requires your own server/env keys).
- `POST /v1/chat` currently returns conversational `COMPLETE` plans (text/memory/device-status aware); image pixel inspection on this FastAPI text adapter is **not** enabled yet (use direct Gemini BYOK or the Node `backend/` for image Vision + `/v1/live-token` Gemini Live ephemeral tokens).
