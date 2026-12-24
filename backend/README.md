# KRISHNA AI ULTRA — Cloud Backend Gateway

Zero-dependency Node.js 22 HTTP gateway that keeps your `GEMINI_API_KEY` strictly on the server (never inside the Android APK or GitHub repo).

## Endpoints
- `GET /health` — status, model, auth flag, daily request count (never exposes secrets).
- `POST /v1/chat` — accepts JSON from `BackendGatewayProvider` (supports all 7 modes, memories, multi-turn history, optional base64 Vision images) and forwards to `POST https://generativelanguage.googleapis.com/v1beta/interactions`.
- `POST /v1/search` — optional Brave Search API proxy (`BRAVE_SEARCH_API_KEY`). Returns HTTP `501` if unconfigured (no scraping).

## Run Locally & Test
```bash
node --test test/server.test.js
GEMINI_API_KEY=... BACKEND_AUTH_TOKEN=... npm start
```

## Deploy to Cloud Run (Optional — Free Tier / Billing Notes)
```bash
gcloud run deploy krishna-ai-gateway \
  --source . \
  --region us-east1 \
  --allow-unauthenticated \
  --set-env-vars "BACKEND_AUTH_TOKEN=<strong-token>,RATE_LIMIT_PER_MIN=30,DAILY_REQUEST_CAP=500"
# Store GEMINI_API_KEY in Secret Manager and mount via --set-secrets
```
**Cost honesty:** Cloud Run has a monthly free tier, and Gemini API offers limited free-tier quotas depending on model/account, **not unlimited free usage**. Always set `BACKEND_AUTH_TOKEN`, rate limits, and billing budgets.
