# max-jarvis-api — 24/7 Cloud Backend API (FastAPI + Gemini + Groq + OpenRouter Free Backup)

Lightweight FastAPI gateway for **KRISHNA AI / MAX-JARVIS** with 3-tier automatic failover:
1. **Gemini** (`google-genai` SDK, `gemini-3.6-flash` — AI Studio free tier / paid)
2. **Groq** (`llama-3.3-70b-versatile` — free tier backup)
3. **OpenRouter** (`meta-llama/llama-3.3-70b-instruct:free` — free model fallback via stdlib `urllib`)

> **Security:** Never hardcode API keys. Set `GEMINI_API_KEY`, `GROQ_API_KEY`, `OPENROUTER_API_KEY`, and optionally `MAX_API_TOKEN` as server environment variables.

## Local Run
```bash
cd max-jarvis-api
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
export GEMINI_API_KEY="your-key"
export GROQ_API_KEY="your-groq-key" # optional 2nd-tier backup
export OPENROUTER_API_KEY="your-openrouter-key" # optional 3rd-tier free backup
export MAX_API_TOKEN="optional-bearer-token"
uvicorn main:app --host 0.0.0.0 --port 8080
```

## Endpoints
- `GET /` — health check (reports boolean config status without exposing keys)
- `POST /ask` — `{ "message": "...", "battery": 85, "hour": 22, "memories": ["..."] }` → `{ "reply": "...", "engine": "gemini|groq-backup|openrouter-free-backup|none" }`

## Deploy
Compatible with Render / Railway / Cloud Run using `Procfile` (`uvicorn main:app --host 0.0.0.0 --port ${PORT:-8080}`).
*(Note: Not auto-deployed to avoid unprompted paid cloud resources.)*
