import importlib.util
import sys
import types
import unittest
from pathlib import Path

# Allow running logic tests even when optional fastapi/pydantic aren't installed in devbox
API_DIR = Path(__file__).parent
if importlib.util.find_spec("fastapi") is None:
    print("Note: fastapi not installed globally — skipping import test; install max-jarvis-api/requirements.txt in venv to run.")


class MaxJarvisApiLogicTests(unittest.TestCase):
    def test_imports_and_fallback_when_fastapi_available(self):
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
        res = main.ask_with_fallback(
            req,
            gemini_key="fake-g",
            groq_key="fake-q",
            gemini_fn=lambda *_: (_ for _ in ()).throw(RuntimeError("429 quota")),
            groq_fn=lambda ctx, *_: f"backup ok: {ctx}",
        )
        self.assertEqual(res.engine, "groq-backup")
        self.assertIn("LOW BATTERY", res.reply)
        self.assertIn("Exam maths tomorrow 8am", res.reply)

        res_or = main.ask_with_fallback(
            req,
            gemini_key="fake-g",
            groq_key="fake-q",
            openrouter_key="fake-or",
            gemini_fn=lambda *_: (_ for _ in ()).throw(RuntimeError("429")),
            groq_fn=lambda *_: (_ for _ in ()).throw(RuntimeError("429")),
            openrouter_fn=lambda ctx, *_: f"or ok: {ctx}",
        )
        self.assertEqual(res_or.engine, "openrouter-free-backup")
        self.assertIn("Exam maths tomorrow 8am", res_or.reply)


if __name__ == "__main__":
    unittest.main()
