import json
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

from agent import (
    list_safe_files,
    make_handler,
    open_allowlisted_app,
    read_safe_file,
    resolve_safe_path,
    run_allowlisted_check,
    sanitize_open_url,
    verify_bearer,
    write_safe_file,
)


class DesktopAgentTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "hello.txt").write_text("krishna", encoding="utf-8")
        (self.root / "secret.jks").write_text("nope", encoding="utf-8")
        (self.root / ".env").write_text("KEY=123", encoding="utf-8")
        (self.root / "sub").mkdir()
        self.token = "pair-token-123456"

    def tearDown(self):
        self.tmp.cleanup()

    def test_verify_bearer_constant_time(self):
        self.assertTrue(verify_bearer(f"Bearer {self.token}", self.token))
        self.assertFalse(verify_bearer("Bearer wrong", self.token))
        self.assertFalse(verify_bearer(None, self.token))

    def test_blocks_path_traversal_and_secret_files(self):
        self.assertIsNone(resolve_safe_path(self.root, "../../etc/passwd"))
        code, body = list_safe_files(self.root, "../../etc")
        self.assertEqual(code, 403)
        self.assertIn("error", body)

        c1, _ = read_safe_file(self.root, "secret.jks")
        c2, _ = read_safe_file(self.root, ".env")
        c3, _ = write_safe_file(self.root, "evil.exe", "bad")
        self.assertEqual(c1, 403)
        self.assertEqual(c2, 403)
        self.assertEqual(c3, 403)

    def test_write_and_read_file_roundtrip_inside_root(self):
        code, w = write_safe_file(self.root, "notes/plan.txt", "study maths")
        self.assertEqual(code, 200)
        self.assertTrue(w["ok"])
        r_code, r = read_safe_file(self.root, "notes/plan.txt")
        self.assertEqual(r_code, 200)
        self.assertEqual(r["content"], "study maths")

    def test_sanitize_open_url_and_allowlisted_apps(self):
        self.assertEqual(sanitize_open_url("youtube.com"), "https://youtube.com")
        self.assertEqual(sanitize_open_url("http://example.com"), "http://example.com")
        self.assertIsNone(sanitize_open_url("javascript:alert(1)"))
        self.assertIsNone(sanitize_open_url("file:///etc/passwd"))
        code, _ = open_allowlisted_app("powershell_evil")
        self.assertEqual(code, 403)

    def test_rejects_disallowed_command(self):
        code, body = run_allowlisted_check(self.root, "rm -rf /")
        self.assertEqual(code, 403)
        self.assertIn("allowed", body)

    def test_http_lifecycle_tasks_cancel_and_disconnect(self):
        server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(self.token, self.root, "TEST-PC"))
        port = server.server_address[1]
        t = threading.Thread(target=server.serve_forever, daemon=True)
        t.start()
        headers = {"Authorization": f"Bearer {self.token}", "Content-Type": "application/json"}
        try:
            # Unauthenticated API must fail 401
            with self.assertRaises(urllib.error.HTTPError) as ctx:
                urllib.request.urlopen(f"http://127.0.0.1:{port}/health", timeout=3)
            self.assertEqual(ctx.exception.code, 401)

            # Local dashboard renders cleanly
            with urllib.request.urlopen(f"http://127.0.0.1:{port}/dashboard", timeout=3) as dash:
                self.assertIn("KRISHNA AI Desktop Agent", dash.read().decode("utf-8"))

            # Start async allowlisted task
            req = urllib.request.Request(
                f"http://127.0.0.1:{port}/tasks/start",
                data=json.dumps({"check": "python_version"}).encode("utf-8"),
                headers=headers,
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=5) as resp:
                self.assertEqual(resp.status, 202)
                task_id = json.loads(resp.read().decode("utf-8"))["task"]["id"]

            # Poll until completed
            final = None
            for _ in range(20):
                poll = urllib.request.Request(f"http://127.0.0.1:{port}/tasks/{task_id}", headers=headers)
                with urllib.request.urlopen(poll, timeout=3) as pr:
                    final = json.loads(pr.read().decode("utf-8"))["task"]
                if final["status"] in ("completed", "failed"):
                    break
                time.sleep(0.1)
            self.assertIsNotNone(final)
            self.assertEqual(final["status"], "completed")
            self.assertIn("Python", final["output"])

            # Disconnect endpoint
            disc = urllib.request.Request(
                f"http://127.0.0.1:{port}/disconnect",
                data=b"{}",
                headers=headers,
                method="POST",
            )
            with urllib.request.urlopen(disc, timeout=3) as dr:
                self.assertEqual(dr.status, 200)
                self.assertTrue(json.loads(dr.read().decode("utf-8"))["disconnected"])
        finally:
            server.shutdown()
            server.server_close()


if __name__ == "__main__":
    unittest.main()
