import test from "node:test";
import assert from "node:assert/strict";
import { createGatewayServer } from "../server.js";

async function withServer(options, fn) {
  const server = createGatewayServer(options);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  const baseUrl = `http://127.0.0.1:${addr.port}`;
  try {
    await fn(baseUrl);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test("GET /health reports gateway metadata without leaking secrets", async () => {
  await withServer({ geminiApiKey: "secret-key-value", authToken: "top-secret-token" }, async (base) => {
    const res = await fetch(`${base}/health`);
    assert.equal(res.status, 200);
    const data = await res.json();
    assert.equal(data.ok, true);
    assert.equal(data.geminiConfigured, true);
    assert.equal(data.authRequired, true);
    const raw = JSON.stringify(data);
    assert.ok(!raw.includes("secret-key-value"));
    assert.ok(!raw.includes("top-secret-token"));
  });
});

test("POST /v1/chat enforces Bearer token and returns 503 when Gemini key missing", async () => {
  await withServer({ geminiApiKey: "", authToken: "my-token" }, async (base) => {
    const unauth = await fetch(`${base}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userCommand: "hi" })
    });
    assert.equal(unauth.status, 401);

    const noKey = await fetch(`${base}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer my-token" },
      body: JSON.stringify({ userCommand: "hi" })
    });
    assert.equal(noKey.status, 503);
  });
});

test("POST /v1/chat forwards to Gemini Interactions API and returns structured plan", async () => {
  const fakePlan = {
    thought: "Answer simply",
    status: "done",
    spoken_reply_hinglish: "Ji Sir, ready hoon!",
    sources: [{ title: "Android Docs", url: "https://developer.android.com" }],
    next_action: { type: "COMPLETE", reason: "Done" }
  };
  let sawHeaderKey = "";
  const mockFetch = async (_url, init) => {
    sawHeaderKey = init.headers["x-goog-api-key"];
    return new Response(
      JSON.stringify({
        steps: [{ type: "model_output", content: [{ type: "text", text: JSON.stringify(fakePlan) }] }]
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  };

  await withServer({ geminiApiKey: "fake-api-key", authToken: "tok", fetchImpl: mockFetch, rateLimitPerMin: 2 }, async (base) => {
    const r1 = await fetch(`${base}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer tok" },
      body: JSON.stringify({ userCommand: "Namaste", mode: "VOICE" })
    });
    assert.equal(r1.status, 200);
    assert.equal(sawHeaderKey, "fake-api-key");
    const json = await r1.json();
    assert.equal(json.plan.spoken_reply_hinglish, "Ji Sir, ready hoon!");
    assert.equal(json.plan.next_action.type, "COMPLETE");

    const r2 = await fetch(`${base}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer tok" },
      body: JSON.stringify({ userCommand: "Second" })
    });
    assert.equal(r2.status, 200);

    const r3 = await fetch(`${base}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: "Bearer tok" },
      body: JSON.stringify({ userCommand: "Third should rate limit" })
    });
    assert.equal(r3.status, 429);
  });
});

test("POST /v1/search returns 501 honestly when search API key missing", async () => {
  await withServer({ braveSearchKey: "" }, async (base) => {
    const res = await fetch(`${base}/v1/search`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ query: "android 16" })
    });
    assert.equal(res.status, 501);
  });
});

test("POST /v1/live-token enforces auth and mints constrained ephemeral token", async () => {
  let calledUrl = "";
  const mockFetch = async (url, init) => {
    calledUrl = url;
    assert.equal(init.headers["x-goog-api-key"], "srv-key");
    const body = JSON.parse(init.body);
    assert.equal(body.liveConnectConstraints.model, "models/gemini-3.8-live");
    return new Response(JSON.stringify({ name: "auth_tokens/ephemeral-123" }), {
      status: 200,
      headers: { "Content-Type": "application/json" }
    });
  };
  await withServer({ geminiApiKey: "srv-key", authToken: "tok", fetchImpl: mockFetch }, async (base) => {
    const unauth = await fetch(`${base}/v1/live-token`, { method: "POST" });
    assert.equal(unauth.status, 401);

    const ok = await fetch(`${base}/v1/live-token`, {
      method: "POST",
      headers: { Authorization: "Bearer tok" }
    });
    assert.equal(ok.status, 200);
    const data = await ok.json();
    assert.equal(data.token, "auth_tokens/ephemeral-123");
    assert.equal(data.model, "gemini-3.8-live");
    assert.ok(calledUrl.includes("/v1beta/auth_tokens"));
  });
});
