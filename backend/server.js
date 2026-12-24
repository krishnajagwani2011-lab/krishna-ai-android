import http from "node:http";
import crypto from "node:crypto";
import { pathToFileURL } from "node:url";

const GEMINI_INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions";
const MAX_BODY_BYTES = 3 * 1024 * 1024; // 3 MB ceiling (accommodates <=1.5 MB base64 vision images)

const MODE_INSTRUCTIONS = {
  ASSISTANT: "Act as a calm, loyal personal AI assistant replying in Hindi, English, or Hinglish matching the user.",
  VOICE: "Keep answers short (1-3 crisp sentences), warm, and easy to read aloud via TTS.",
  STUDY: "Act as a patient teacher explaining clearly with examples, bullets, and realistic study steps.",
  CODING: "Act as a senior engineer providing clean code, root-cause debugging, and concise explanations.",
  WEB_SEARCH: "Summarize verified facts honestly and include source URLs when provided.",
  AUTOMATION: "Convert commands into safe structured Android tool calls (never bypass security prompts).",
  PRODUCTIVITY: "Organize schedules, notes, tasks, priorities, and concise summaries."
};

const VALID_ACTIONS = [
  "OPEN_APP", "OPEN_PLAY_STORE", "OPEN_WEBSITE", "WEB_SEARCH",
  "OPEN_YOUTUBE_SEARCH", "OPEN_MAPS_SEARCH", "OPEN_CALCULATOR", "OPEN_SETTINGS",
  "OPEN_DIAL_SCREEN", "PREPARE_EMAIL_DRAFT", "CREATE_NOTE", "CREATE_REMINDER",
  "SAVE_MEMORY", "CLICK_TEXT", "TYPE_TEXT", "SCROLL", "GLOBAL_BACK", "GLOBAL_HOME",
  "OPEN_CAMERA_VIDEO", "OPEN_SHARE_VIDEO", "SEND_SMS_INTENT",
  "HEALTH_CHECK", "READ_NOTIFICATIONS", "CLEAN_BACKGROUND_APPS", "CLOSE_ACTIVE_APP",
  "PC_OPEN_APP", "PC_OPEN_URL", "PC_RUN_CHECK",
  "WAIT", "COMPLETE", "REQUEST_USER_HELP", "SECURITY_BLOCK"
];

function constantTimeEquals(a, b) {
  const bufA = Buffer.from(String(a ?? ""), "utf8");
  const bufB = Buffer.from(String(b ?? ""), "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff"
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        req.destroy();
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const raw = Buffer.concat(chunks).toString("utf8");
        resolve(raw ? JSON.parse(raw) : {});
      } catch {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function extractModelText(data) {
  if (Array.isArray(data?.steps)) {
    for (let i = data.steps.length - 1; i >= 0; i--) {
      const step = data.steps[i];
      if (step?.type === "model_output" && Array.isArray(step.content)) {
        const txt = step.content
          .filter((p) => p?.type === "text" && typeof p.text === "string")
          .map((p) => p.text)
          .join("");
        if (txt.trim()) return txt;
      }
    }
  }
  if (Array.isArray(data?.outputs)) {
    for (let i = data.outputs.length - 1; i >= 0; i--) {
      const txt = data.outputs[i]?.text;
      if (typeof txt === "string" && txt.trim()) return txt;
    }
  }
  return null;
}

function cleanJsonFences(text) {
  const trimmed = String(text || "").trim();
  if (trimmed.startsWith("```")) {
    return trimmed.replace(/^```json\s*/i, "").replace(/^```\s*/, "").replace(/\s*```$/, "").trim();
  }
  return trimmed;
}

export function createGatewayServer(options = {}) {
  const geminiApiKey = options.geminiApiKey ?? process.env.GEMINI_API_KEY ?? "";
  const authToken = options.authToken ?? process.env.BACKEND_AUTH_TOKEN ?? "";
  const braveSearchKey = options.braveSearchKey ?? process.env.BRAVE_SEARCH_API_KEY ?? "";
  const defaultModel = options.defaultModel ?? process.env.DEFAULT_MODEL ?? "gemini-3.6-flash";
  const rateLimitPerMin = Number(options.rateLimitPerMin ?? process.env.RATE_LIMIT_PER_MIN ?? 30);
  const dailyCap = Number(options.dailyCap ?? process.env.DAILY_REQUEST_CAP ?? 500);
  const fetchImpl = options.fetchImpl ?? globalThis.fetch;

  const ipHits = new Map();
  let currentDay = new Date().toISOString().slice(0, 10);
  let dailyCount = 0;

  function checkDayReset() {
    const today = new Date().toISOString().slice(0, 10);
    if (today !== currentDay) {
      currentDay = today;
      dailyCount = 0;
    }
  }

  function isRateLimited(ip) {
    const now = Date.now();
    const cutoff = now - 60_000;
    const prev = (ipHits.get(ip) || []).filter((t) => t > cutoff);
    if (prev.length >= rateLimitPerMin) {
      ipHits.set(ip, prev);
      return true;
    }
    prev.push(now);
    ipHits.set(ip, prev);
    return false;
  }

  function checkAuth(req) {
    if (!authToken) return true;
    const header = req.headers.authorization || "";
    const provided = header.startsWith("Bearer ") ? header.slice(7).trim() : "";
    return Boolean(provided) && constantTimeEquals(provided, authToken);
  }

  return http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url || "/", "http://localhost");
      const ip = (req.headers["x-forwarded-for"] || req.socket.remoteAddress || "local").toString().split(",")[0].trim();

      if (req.method === "GET" && url.pathname === "/health") {
        checkDayReset();
        return sendJson(res, 200, {
          ok: true,
          service: "krishna-ai-gateway",
          version: "3.0.0",
          model: defaultModel,
          authRequired: Boolean(authToken),
          geminiConfigured: Boolean(geminiApiKey),
          searchConfigured: Boolean(braveSearchKey),
          dailyRequestsUsed: dailyCount,
          dailyCap
        });
      }

      if (!checkAuth(req)) {
        return sendJson(res, 401, { error: "Unauthorized: invalid or missing Bearer token." });
      }

      if (req.method === "POST" && url.pathname === "/v1/chat") {
        checkDayReset();
        if (isRateLimited(ip)) {
          return sendJson(res, 429, { error: "Rate limit exceeded. Please wait a minute." });
        }
        if (dailyCount >= dailyCap) {
          return sendJson(res, 429, { error: "Daily API request budget reached." });
        }
        if (!geminiApiKey) {
          return sendJson(res, 503, { error: "Server GEMINI_API_KEY is not configured." });
        }

        const body = await readJsonBody(req);
        const userCommand = String(body.userCommand || "").trim();
        if (!userCommand) {
          return sendJson(res, 400, { error: "userCommand is required." });
        }

        const mode = MODE_INSTRUCTIONS[body.mode] ? body.mode : "ASSISTANT";
        const model = String(body.model || defaultModel).trim() || defaultModel;
        const assistantName = String(body.assistantName || "KRISHNA AI").slice(0, 60);
        const personalityHint = String(body.personalityHint || "").slice(0, 1200);
        const chatHistory = Array.isArray(body.chatHistory) ? body.chatHistory.slice(-8) : [];
        const stepHistory = Array.isArray(body.stepHistory) ? body.stepHistory.slice(-8) : [];

        const prompt = [
          `ACTIVE MODE: ${mode}`,
          `USER COMMAND: "${userCommand}"`,
          `ACTIVE APP PACKAGE: ${String(body.activePackage || "")}`,
          `LIVE HEALTH: ${String(body.healthSummary || "")}`,
          `USER-APPROVED MEMORIES:\n${String(body.memoriesSummary || "None")}`,
          `RECENT CONVERSATION:\n${chatHistory.map((m) => `${String(m.role || "user").toUpperCase()}: ${String(m.content || "")}`).join("\n") || "None"}`,
          `AVAILABLE APPS: ${String(body.installedAppsSummary || "(none)")}`,
          `PREVIOUS STEPS:\n${stepHistory.join("\n") || "None"}`,
          `SCREEN SUMMARY:\n${String(body.screenSummary || "(unavailable)")}`,
          "Respond in JSON with thought, status, spoken_reply_hinglish, sources, and next_action."
        ].join("\n\n");

        const instruction = [
          `You are ${assistantName}, a loyal, intelligent Android personal AI assistant replying in Hindi, English, or Hinglish matching the user.`,
          `MODE GUIDANCE (${mode}): ${MODE_INSTRUCTIONS[mode]}`,
          personalityHint ? `PERSONALITY:\n${personalityHint}` : "",
          "Never store or request passwords, OTPs, tokens, or UPI PINs. Mark is_irreversible=true for sending messages, posting, uploading, or deleting."
        ].filter(Boolean).join("\n");

        const schema = {
          type: "object",
          required: ["thought", "status", "spoken_reply_hinglish", "next_action"],
          properties: {
            thought: { type: "string" },
            status: { type: "string", enum: ["continue", "done", "need_user", "blocked"] },
            spoken_reply_hinglish: { type: "string" },
            sources: {
              type: "array",
              items: {
                type: "object",
                properties: {
                  title: { type: "string" },
                  url: { type: "string" }
                }
              }
            },
            next_action: {
              type: "object",
              required: ["type", "reason"],
              properties: {
                type: { type: "string", enum: VALID_ACTIONS },
                target_app: { type: "string" },
                target_text: { type: "string" },
                text_input: { type: "string" },
                direction: { type: "string" },
                reason: { type: "string" },
                is_irreversible: { type: "boolean" }
              }
            }
          }
        };

        const inputVal = body.imageBase64
          ? [
              { type: "text", text: prompt },
              {
                type: "image",
                mime_type: String(body.imageMimeType || "image/jpeg"),
                data: String(body.imageBase64)
              }
            ]
          : prompt;

        const upstreamResp = await fetchImpl(GEMINI_INTERACTIONS_URL, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": geminiApiKey
          },
          body: JSON.stringify({
            model,
            system_instruction: instruction,
            input: inputVal,
            response_format: {
              type: "text",
              mime_type: "application/json",
              schema
            }
          })
        });

        const rawUpstream = await upstreamResp.text();
        if (!upstreamResp.ok) {
          return sendJson(res, upstreamResp.status, {
            error: `Upstream Gemini HTTP ${upstreamResp.status}`,
            detail: rawUpstream.slice(0, 200)
          });
        }

        dailyCount++;
        const parsedOuter = JSON.parse(rawUpstream);
        const text = extractModelText(parsedOuter);
        if (!text) {
          return sendJson(res, 502, { error: "Gemini response missing text output." });
        }
        const plan = JSON.parse(cleanJsonFences(text));
        return sendJson(res, 200, { plan });
      }

      if (req.method === "POST" && url.pathname === "/v1/search") {
        if (!braveSearchKey) {
          return sendJson(res, 501, {
            error: "Search provider not configured. Set BRAVE_SEARCH_API_KEY on the server to enable /v1/search."
          });
        }
        const body = await readJsonBody(req);
        const query = String(body.query || "").trim();
        if (!query) return sendJson(res, 400, { error: "query is required." });
        const searchResp = await fetchImpl(
          `https://api.search.brave.com/res/v1/web/search?q=${encodeURIComponent(query)}&count=5`,
          { headers: { Accept: "application/json", "X-Subscription-Token": braveSearchKey } }
        );
        if (!searchResp.ok) {
          return sendJson(res, searchResp.status, { error: `Search API HTTP ${searchResp.status}` });
        }
        const data = await searchResp.json();
        const results = (data?.web?.results || []).slice(0, 5).map((r) => ({
          title: r.title,
          url: r.url,
          description: r.description
        }));
        return sendJson(res, 200, { query, results });
      }

      if (req.method === "POST" && url.pathname === "/v1/live-token") {
        checkDayReset();
        if (isRateLimited(ip)) {
          return sendJson(res, 429, { error: "Rate limit exceeded. Please wait a minute." });
        }
        if (dailyCount >= dailyCap) {
          return sendJson(res, 429, { error: "Daily API request budget reached." });
        }
        if (!geminiApiKey) {
          return sendJson(res, 503, { error: "Server GEMINI_API_KEY is not configured." });
        }
        const now = Date.now();
        const expireTime = new Date(now + 30 * 60 * 1000).toISOString();
        const newSessionExpireTime = new Date(now + 60 * 1000).toISOString();
        const tokenResp = await fetchImpl("https://generativelanguage.googleapis.com/v1beta/auth_tokens", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": geminiApiKey
          },
          body: JSON.stringify({
            uses: 1,
            expireTime,
            newSessionExpireTime,
            liveConnectConstraints: {
              model: "models/gemini-3.8-live",
              config: {
                sessionResumption: {},
                responseModalities: ["AUDIO"]
              }
            }
          })
        });
        const rawTok = await tokenResp.text();
        if (!tokenResp.ok) {
          return sendJson(res, tokenResp.status, {
            error: `Live token provisioning HTTP ${tokenResp.status}`,
            detail: rawTok.slice(0, 200)
          });
        }
        dailyCount++;
        const tokJson = JSON.parse(rawTok);
        return sendJson(res, 200, {
          token: tokJson.name,
          expireTime,
          model: "gemini-3.8-live"
        });
      }

      return sendJson(res, 404, { error: "Not found" });
    } catch (err) {
      const status = err?.statusCode || 500;
      return sendJson(res, status, { error: err?.message || "Internal server error" });
    }
  });
}

if (import.meta.url === pathToFileURL(process.argv[1] || "").href) {
  const port = Number(process.env.PORT || 8080);
  const server = createGatewayServer();
  server.listen(port, "0.0.0.0", () => {
    console.log(`KRISHNA AI Gateway listening on port ${port}`);
  });
}
