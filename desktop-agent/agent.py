"""
KRISHNA AI ULTRA — Optional Paired Companion Desktop Agent (Windows / Linux / macOS)

Security model:
- Binds strictly to 127.0.0.1 (use `adb reverse tcp:8787 tcp:8787` or an authenticated HTTPS tunnel).
- Requires KRISHNA_PAIRING_TOKEN environment variable (constant-time Bearer auth on every route).
- Restricts file inspection to KRISHNA_APPROVED_ROOT (blocks path traversal & symlinks escaping root).
- Exposes ONLY allowlisted non-destructive read/check commands (never arbitrary shell execution).
"""
from __future__ import annotations

import hmac
import json
import os
import platform
import subprocess
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from typing import Dict, List, Optional, Tuple


ALLOWED_CHECKS: Dict[str, List[str]] = {
    "git_status": ["git", "status", "-s"],
    "python_version": ["python3", "--version"],
    "node_version": ["node", "--version"],
}


def resolve_safe_path(approved_root: Path, rel_path: str) -> Optional[Path]:
    root_real = approved_root.resolve()
    cleaned = (rel_path or "").strip().lstrip("/\\")
    target = (root_real / cleaned).resolve()
    try:
        common = os.path.commonpath([str(root_real), str(target)])
    except ValueError:
        return None
    if common != str(root_real):
        return None
    return target


def verify_bearer(auth_header: Optional[str], expected_token: str) -> bool:
    if not expected_token or not auth_header:
        return False
    if not auth_header.startswith("Bearer "):
        return False
    provided = auth_header[7:].strip()
    return hmac.compare_digest(provided, expected_token)


def list_safe_files(approved_root: Path, rel_dir: str = "") -> Tuple[int, dict]:
    target = resolve_safe_path(approved_root, rel_dir)
    if target is None or not target.exists() or not target.is_dir():
        return 403, {"error": "Path outside approved root or not a directory."}
    entries = []
    for child in sorted(target.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower()))[:100]:
        entries.append({
            "name": child.name,
            "isDir": child.is_dir(),
            "sizeBytes": child.stat().st_size if child.is_file() else 0,
        })
    return 200, {"root": approved_root.name, "entries": entries}


def run_allowlisted_check(approved_root: Path, check_name: str) -> Tuple[int, dict]:
    cmd = ALLOWED_CHECKS.get(check_name)
    if cmd is None:
        return 403, {
            "error": f"Command '{check_name}' is not allowlisted.",
            "allowed": sorted(ALLOWED_CHECKS.keys()),
        }
    try:
        proc = subprocess.run(
            cmd,
            cwd=str(approved_root.resolve()),
            capture_output=True,
            text=True,
            timeout=10,
            check=False,
        )
        return 200, {
            "check": check_name,
            "exitCode": proc.returncode,
            "stdout": proc.stdout.strip()[:2000],
            "stderr": proc.stderr.strip()[:500],
        }
    except FileNotFoundError:
        return 404, {"error": f"Tool not installed for check '{check_name}'."}
    except subprocess.TimeoutExpired:
        return 504, {"error": "Allowlisted check timed out."}


def make_handler(pairing_token: str, approved_root: Path):
    class KrishnaDesktopHandler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args) -> None:  # noqa: A002
            return

        def _send(self, code: int, payload: dict) -> None:
            raw = json.dumps(payload).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(raw)

        def _authorized(self) -> bool:
            if not verify_bearer(self.headers.get("Authorization"), pairing_token):
                self._send(401, {"error": "Unauthorized: valid Bearer pairing token required."})
                return False
            return True

        def _read_json(self) -> dict:
            length = int(self.headers.get("Content-Length", "0"))
            if length > 64_000:
                return {}
            body = self.rfile.read(length) if length > 0 else b"{}"
            try:
                return json.loads(body.decode("utf-8"))
            except json.JSONDecodeError:
                return {}

        def do_GET(self) -> None:  # noqa: N802
            if not self._authorized():
                return
            if self.path == "/health":
                self._send(200, {"ok": True, "agent": "krishna-desktop-agent", "version": "3.0.0"})
            elif self.path == "/status":
                self._send(200, {
                    "ok": True,
                    "os": platform.system(),
                    "approvedRootName": approved_root.resolve().name,
                    "allowedChecks": sorted(ALLOWED_CHECKS.keys()),
                })
            else:
                self._send(404, {"error": "Not found"})

        def do_POST(self) -> None:  # noqa: N802
            if not self._authorized():
                return
            payload = self._read_json()
            if self.path == "/list-files":
                code, resp = list_safe_files(approved_root, str(payload.get("dir", "")))
                self._send(code, resp)
            elif self.path == "/run-check":
                code, resp = run_allowlisted_check(approved_root, str(payload.get("check", "")))
                self._send(code, resp)
            else:
                self._send(404, {"error": "Not found"})

    return KrishnaDesktopHandler


def main() -> None:
    token = os.environ.get("KRISHNA_PAIRING_TOKEN", "").strip()
    if len(token) < 12:
        raise SystemExit("Refusing to start: set KRISHNA_PAIRING_TOKEN (at least 12 characters).")
    root = Path(os.environ.get("KRISHNA_APPROVED_ROOT", os.getcwd()))
    if not root.exists() or not root.is_dir():
        raise SystemExit(f"Invalid KRISHNA_APPROVED_ROOT: {root}")
    port = int(os.environ.get("KRISHNA_AGENT_PORT", "8787"))
    server = HTTPServer(("127.0.0.1", port), make_handler(token, root))
    print(f"KRISHNA Desktop Agent listening on http://127.0.0.1:{port} (root={root.name})")
    server.serve_forever()


if __name__ == "__main__":
    main()
