import json
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from http.server import HTTPServer
from pathlib import Path

from agent import list_safe_files, make_handler, resolve_safe_path, run_allowlisted_check, verify_bearer


class DesktopAgentTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "hello.txt").write_text("krishna", encoding="utf-8")
        (self.root / "sub").mkdir()
        self.token = "pair-token-123456"

    def tearDown(self):
        self.tmp.cleanup()

    def test_verify_bearer_constant_time(self):
        self.assertTrue(verify_bearer(f"Bearer {self.token}", self.token))
        self.assertFalse(verify_bearer("Bearer wrong", self.token))
        self.assertFalse(verify_bearer(None, self.token))

    def test_blocks_path_traversal(self):
        self.assertIsNone(resolve_safe_path(self.root, "../../etc/passwd"))
        code, body = list_safe_files(self.root, "../../etc")
        self.assertEqual(code, 403)
        self.assertIn("error", body)

    def test_lists_files_inside_approved_root(self):
        code, body = list_safe_files(self.root, "")
        self.assertEqual(code, 200)
        names = [e["name"] for e in body["entries"]]
        self.assertIn("hello.txt", names)
        self.assertIn("sub", names)

    def test_rejects_disallowed_command(self):
        code, body = run_allowlisted_check(self.root, "rm -rf /")
        self.assertEqual(code, 403)
        self.assertIn("allowed", body)

    def test_http_health_and_auth(self):
        server = HTTPServer(("127.0.0.1", 0), make_handler(self.token, self.root))
        port = server.server_address[1]
        t = threading.Thread(target=server.serve_forever, daemon=True)
        t.start()
        try:
            with self.assertRaises(urllib.error.HTTPError) as ctx:
                urllib.request.urlopen(f"http://127.0.0.1:{port}/health", timeout=3)
            self.assertEqual(ctx.exception.code, 401)

            req = urllib.request.Request(
                f"http://127.0.0.1:{port}/health",
                headers={"Authorization": f"Bearer {self.token}"},
            )
            with urllib.request.urlopen(req, timeout=3) as resp:
                self.assertEqual(resp.status, 200)
                data = json.loads(resp.read().decode("utf-8"))
                self.assertTrue(data["ok"])
        finally:
            server.shutdown()
            server.server_close()


if __name__ == "__main__":
    unittest.main()
