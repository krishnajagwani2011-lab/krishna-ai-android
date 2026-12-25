import importlib.util
import sys
import unittest
from pathlib import Path

API_DIR = Path(__file__).parent


class FakeAdapter:
    def __init__(self, name: str, model: str, configured: bool = True, reply: str = "", fail: Exception | None = None):
        self.name = name
        self.model = model
        self._configured = configured
        self._reply = reply
        self._fail = fail

    def is_configured(self) -> bool:
        return self._configured

    def generate(self, prompt: str, system_prompt: str) -> str:
        if self._fail is not None:
            raise self._fail
        return f"{self._reply} | {prompt}"


class MaxJarvisApiLogicTests(unittest.TestCase):
    def test_adapters_fallback_health_and_gateway_contract(self):
        if importlib.util.find_spec("fastapi") is None:
            self.skipTest("fastapi not installed in system python")
        sys.path.insert(0, str(API_DIR))
        import main

        req = main.ChatRequest(
            message="Hey Max kya haal hai",
            battery=12,
            hour=23,
            memories=["Exam maths tomorrow 8am"],
        )

        # Tier 1 fails -> Tier 2 Groq backup succeeds
        res = main.ask_with_fallback(
            req,
            adapters=[
                FakeAdapter("gemini", "gemini-3.6-flash", fail=RuntimeError("429 quota")),
                FakeAdapter("groq-backup", "llama-3.3-70b-versatile", reply="groq ok"),
                FakeAdapter("openrouter-free-backup", "free-model", reply="or ok"),
            ],
        )
        self.assertEqual(res.engine, "groq-backup")
        self.assertIn("LOW BATTERY", res.reply)
        self.assertIn("Exam maths tomorrow 8am", res.reply)
        self.assertEqual(res.attempts, ["gemini:error", "groq-backup:ok"])

        # Tier 1 & 2 fail -> Tier 3 OpenRouter free backup succeeds
        res_or = main.ask_with_fallback(
            req,
            adapters=[
                FakeAdapter("gemini", "gemini-3.6-flash", fail=RuntimeError("429")),
                FakeAdapter("groq-backup", "llama-3.3-70b-versatile", fail=RuntimeError("timeout")),
                FakeAdapter("openrouter-free-backup", "free-model", reply="or ok"),
            ],
        )
        self.assertEqual(res_or.engine, "openrouter-free-backup")
        self.assertEqual(res_or.attempts, ["gemini:error", "groq-backup:error", "openrouter-free-backup:ok"])

        # None configured -> graceful honest reply
        res_none = main.ask_with_fallback(req, adapters=[FakeAdapter("gemini", "m", configured=False)])
        self.assertEqual(res_none.engine, "none")

        # Health payload exposes endpoints & boolean config flags
        health = main.health_check()
        self.assertEqual(health["status"], "ok")
        self.assertIn("/ask", health["endpoints"])
        self.assertIn("/v1/chat", health["endpoints"])


if __name__ == "__main__":
    unittest.main()
