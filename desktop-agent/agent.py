"""
KRISHNA AI ULTRA v3.2.0 — Companion Windows / Cross-Platform Desktop Agent

Security model:
- Binds strictly to 127.0.0.1 by default (use `adb reverse tcp:8787 tcp:8787` or an authenticated HTTPS tunnel).
- Requires KRISHNA_PAIRING_TOKEN (>= 12 chars) or explicit `--auto-token` (constant-time Bearer auth on every API route).
- Restricts file read/write/listing strictly inside KRISHNA_APPROVED_ROOT (blocks path traversal, symlinks escaping root, and secret files).
- Executes ONLY allowlisted apps and non-destructive project/build commands (zero `shell=True`, zero arbitrary shell execution).
- Provides real async task tracking with live stdout/stderr tail logs and remote cancellation.
"""
from __future__ import annotations

import argparse
import hmac
import json
import os
import platform
import secrets
import shutil
import subprocess
import threading
import time
import uuid
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Dict, List, Optional, Tuple


VERSION = "3.2.0"

ALLOWED_CHECKS: Dict[str, List[str]] = {
    "git_status": ["git", "status", "-s"],
    "git_diff_stat": ["git", "diff", "--stat"],
    "python_version": ["python", "--version"] if platform.system() == "Windows" else ["python3", "--version"],
    "node_version": ["node", "--version"],
    "gradle_help": ["cmd", "/c", "gradlew.bat", "--version"] if platform.system() == "Windows" else ["gradle", "--version"],
    "gradle_test_debug": ["cmd", "/c", "gradlew.bat", "testDebugUnitTest", "--no-daemon"] if platform.system() == "Windows" else ["gradle", "testDebugUnitTest", "--no-daemon"],
    "gradle_assemble_debug": ["cmd", "/c", "gradlew.bat", "assembleDebug", "--no-daemon"] if platform.system() == "Windows" else ["gradle", "assembleDebug", "--no-daemon"],
    "npm_test": ["npm.cmd", "test"] if platform.system() == "Windows" else ["npm", "test"],
    "python_unittest": ["python", "-m", "unittest"] if platform.system() == "Windows" else ["python3", "-m", "unittest"],
}

ALLOWED_APP_CANDIDATES: Dict[str, List[str]] = {
    "android_studio": [
        r"C:\Program Files\Android\Android Studio\bin\studio64.exe",
        "studio64",
        "studio",
    ],
    "vscode": ["code.cmd", "code"],
    "chrome": [
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        "google-chrome",
        "chromium",
        "chrome",
    ],
    "explorer": ["explorer.exe", "xdg-open"],
    "notepad": ["notepad.exe", "gedit", "nano"],
    "terminal": ["wt.exe", "cmd.exe", "x-terminal-emulator"],
    "calculator": ["calc.exe", "gnome-calculator"],
}

BLOCKED_FILE_NAMES = {
    "keystore.properties",
    ".env",
    "id_rsa",
    "id_ed25519",
    "credentials.json",
    "service-account.json",
}
BLOCKED_EXTENSIONS = {".jks", ".keystore", ".pem", ".key", ".p12", ".pfx", ".exe", ".dll", ".bat", ".ps1"}


def is_secret_or_blocked_file(target: Path) -> bool:
    name = target.name.lower()
    if name in BLOCKED_FILE_NAMES or name.endswith(".env"):
        return True
    if target.suffix.lower() in BLOCKED_EXTENSIONS:
        return True
    return False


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


def sanitize_open_url(raw_url: str) -> Optional[str]:
    trimmed = (raw_url or "").strip()
    if not trimmed or " " in trimmed:
        return None
    lower = trimmed.lower()
    if lower.startswith(("javascript:", "file:", "data:", "content:")):
        return None
    if lower.startswith(("https://", "http://")):
        return trimmed
    if "." in trimmed:
        return f"https://{trimmed}"
    return None


def list_safe_files(approved_root: Path, rel_dir: str = "") -> Tuple[int, dict]:
    target = resolve_safe_path(approved_root, rel_dir)
    if target is None or not target.exists() or not target.is_dir():
        return 403, {"error": "Path outside approved root or not a directory."}
    entries = []
    for child in sorted(target.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower()))[:120]:
        entries.append({
            "name": child.name,
            "relPath": str(child.resolve().relative_to(approved_root.resolve())).replace("\\", "/"),
            "isDir": child.is_dir(),
            "sizeBytes": child.stat().st_size if child.is_file() else 0,
        })
    return 200, {"root": approved_root.name, "dir": rel_dir, "entries": entries}


def read_safe_file(approved_root: Path, rel_path: str) -> Tuple[int, dict]:
    target = resolve_safe_path(approved_root, rel_path)
    if target is None or not target.exists() or not target.is_file():
        return 403, {"error": "File outside approved root or missing."}
    if is_secret_or_blocked_file(target):
        return 403, {"error": "Access blocked for sensitive/binary file type."}
    size = target.stat().st_size
    if size > 65_536:
        return 413, {"error": f"File too large for preview ({size} bytes; max 65536)."}
    try:
        content = target.read_text(encoding="utf-8", errors="replace")
    except OSError as exc:
        return 500, {"error": str(exc)}
    return 200, {"path": rel_path, "sizeBytes": size, "content": content}


def write_safe_file(approved_root: Path, rel_path: str, content: str) -> Tuple[int, dict]:
    if not (rel_path or "").strip():
        return 400, {"error": "relPath is required."}
    target = resolve_safe_path(approved_root, rel_path)
    if target is None:
        return 403, {"error": "Path outside approved root."}
    if is_secret_or_blocked_file(target):
        return 403, {"error": "Refusing to write sensitive or executable file type."}
    encoded = (content or "").encode("utf-8")
    if len(encoded) > 131_072:
        return 413, {"error": "File content exceeds 128 KB limit."}
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(encoded)
    return 200, {"ok": True, "path": rel_path, "bytesWritten": len(encoded)}


def open_allowlisted_app(app_key: str) -> Tuple[int, dict]:
    key = (app_key or "").strip().lower().replace(" ", "_")
    candidates = ALLOWED_APP_CANDIDATES.get(key)
    if not candidates:
        return 403, {
            "error": f"App '{app_key}' is not allowlisted.",
            "allowedApps": sorted(ALLOWED_APP_CANDIDATES.keys()),
        }
    resolved = None
    for cand in candidates:
        if os.path.isabs(cand) and os.path.exists(cand):
            resolved = cand
            break
        found = shutil.which(cand)
        if found:
            resolved = found
            break
    if not resolved:
        return 404, {"error": f"App '{key}' is not installed or not found on PATH."}
    try:
        subprocess.Popen(
            [resolved],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            start_new_session=(platform.system() != "Windows"),
        )
        return 200, {"ok": True, "app": key, "executable": Path(resolved).name}
    except OSError as exc:
        return 500, {"error": f"Failed to launch '{key}': {exc}"}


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
            timeout=60,
            check=False,
        )
        return 200, {
            "check": check_name,
            "exitCode": proc.returncode,
            "stdout": proc.stdout.strip()[:4000],
            "stderr": proc.stderr.strip()[:1000],
        }
    except FileNotFoundError:
        return 404, {"error": f"Tool not installed for check '{check_name}'."}
    except subprocess.TimeoutExpired:
        return 504, {"error": "Allowlisted check timed out."}


class TaskManager:
    """Async allowlisted task runner supporting live progress polling and remote cancellation."""

    def __init__(self, approved_root: Path):
        self.approved_root = approved_root.resolve()
        self._lock = threading.Lock()
        self._tasks: Dict[str, dict] = {}
        self._procs: Dict[str, subprocess.Popen] = {}

    def start_task(self, check_name: str) -> Tuple[int, dict]:
        cmd = ALLOWED_CHECKS.get(check_name)
        if cmd is None:
            return 403, {
                "error": f"Command '{check_name}' is not allowlisted.",
                "allowed": sorted(ALLOWED_CHECKS.keys()),
            }
        task_id = uuid.uuid4().hex[:12]
        now = int(time.time() * 1000)
        record = {
            "id": task_id,
            "check": check_name,
            "status": "queued",
            "progress": 10,
            "exitCode": None,
            "output": "",
            "startedAtMs": now,
            "updatedAtMs": now,
        }
        with self._lock:
            self._tasks[task_id] = record
        thread = threading.Thread(target=self._run, args=(task_id, cmd), daemon=True)
        thread.start()
        return 202, {"ok": True, "task": dict(record)}

    def _run(self, task_id: str, cmd: List[str]) -> None:
        with self._lock:
            rec = self._tasks[task_id]
            rec["status"] = "running"
            rec["progress"] = 35
            rec["updatedAtMs"] = int(time.time() * 1000)
        try:
            proc = subprocess.Popen(
                cmd,
                cwd=str(self.approved_root),
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
            )
            with self._lock:
                self._procs[task_id] = proc
            lines: List[str] = []
            assert proc.stdout is not None
            try:
                for line in proc.stdout:
                    lines.append(line.rstrip("\r\n"))
                    tail = "\n".join(lines[-30:])[-4000:]
                    with self._lock:
                        rec = self._tasks[task_id]
                        if rec["status"] == "cancelled":
                            break
                        rec["output"] = tail
                        rec["progress"] = min(90, rec["progress"] + 5)
                        rec["updatedAtMs"] = int(time.time() * 1000)
            finally:
                proc.stdout.close()
            rc = proc.wait(timeout=5)
            with self._lock:
                rec = self._tasks[task_id]
                if rec["status"] != "cancelled":
                    rec["exitCode"] = rc
                    rec["status"] = "completed" if rc == 0 else "failed"
                    rec["progress"] = 100
                    rec["updatedAtMs"] = int(time.time() * 1000)
                self._procs.pop(task_id, None)
        except Exception as exc:  # noqa: BLE001
            with self._lock:
                rec = self._tasks[task_id]
                if rec["status"] != "cancelled":
                    rec["status"] = "failed"
                    rec["progress"] = 100
                    rec["output"] = f"Error: {exc}"
                    rec["updatedAtMs"] = int(time.time() * 1000)
                self._procs.pop(task_id, None)

    def list_tasks(self) -> List[dict]:
        with self._lock:
            return [dict(t) for t in sorted(self._tasks.values(), key=lambda x: x["startedAtMs"], reverse=True)[:25]]

    def get_task(self, task_id: str) -> Optional[dict]:
        with self._lock:
            rec = self._tasks.get(task_id)
            return dict(rec) if rec else None

    def cancel_task(self, task_id: str) -> Tuple[int, dict]:
        with self._lock:
            rec = self._tasks.get(task_id)
            if not rec:
                return 404, {"error": "Task not found."}
            rec["status"] = "cancelled"
            rec["progress"] = 100
            rec["updatedAtMs"] = int(time.time() * 1000)
            proc = self._procs.pop(task_id, None)
        if proc is not None:
            try:
                proc.terminate()
            except OSError:
                pass
        return 200, {"ok": True, "task": dict(rec)}

    def active_count(self) -> int:
        with self._lock:
            return sum(1 for t in self._tasks.values() if t["status"] in ("queued", "running"))


def render_local_dashboard_html(device_name: str, root_name: str) -> str:
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><title>KRISHNA AI Desktop Agent v{VERSION}</title>
<style>
body{{background:#050911;color:#eef6ff;font-family:system-ui,sans-serif;padding:28px;max-width:720px;margin:auto}}
.card{{background:#0d1726;border:1px solid #213650;border-radius:14px;padding:18px;margin:12px 0}}
h1{{color:#22d3ee;margin:0 0 6px}}code{{background:#08101c;padding:2px 6px;border-radius:6px;color:#10b981}}
</style>
</head>
<body>
<h1>KRISHNA AI Desktop Agent v{VERSION}</h1>
<p>Device: <b>{device_name}</b> • Approved Root: <code>{root_name}</code> • OS: {platform.system()}</p>
<div class="card">
<h3>Secure Phone Pairing</h3>
<p>Copy the Pairing JSON printed in your PC terminal into <b>KRISHNA AI → More → Desktop → Paste Pairing JSON</b>.</p>
<p>Over USB run: <code>adb reverse tcp:8787 tcp:8787</code> (never expose unauthenticated HTTP publicly).</p>
</div>
<div class="card">
<h3>Allowlisted Capabilities</h3>
<p>Apps: <code>{', '.join(sorted(ALLOWED_APP_CANDIDATES.keys()))}</code></p>
<p>Checks: <code>{', '.join(sorted(ALLOWED_CHECKS.keys()))}</code></p>
</div>
</body></html>"""


def make_handler(pairing_token: str, approved_root: Path, device_name: str = ""):
    resolved_name = device_name or platform.node() or "KRISHNA-PC"
    task_manager = TaskManager(approved_root)
    state = {"connectedClients": 0, "lastClientSeenMs": 0}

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

        def _send_html(self, html: str) -> None:
            raw = html.encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(raw)

        def _authorized(self) -> bool:
            if not verify_bearer(self.headers.get("Authorization"), pairing_token):
                self._send(401, {"error": "Unauthorized: valid Bearer pairing token required."})
                return False
            state["lastClientSeenMs"] = int(time.time() * 1000)
            if state["connectedClients"] == 0:
                state["connectedClients"] = 1
            return True

        def _read_json(self) -> dict:
            length = int(self.headers.get("Content-Length", "0"))
            if length > 262_144:
                return {}
            body = self.rfile.read(length) if length > 0 else b"{}"
            try:
                return json.loads(body.decode("utf-8"))
            except json.JSONDecodeError:
                return {}

        def do_GET(self) -> None:  # noqa: N802
            if self.path == "/dashboard":
                self._send_html(render_local_dashboard_html(resolved_name, approved_root.resolve().name))
                return
            if not self._authorized():
                return
            if self.path == "/health":
                self._send(200, {
                    "ok": True,
                    "agent": "krishna-desktop-agent",
                    "version": VERSION,
                    "deviceName": resolved_name,
                    "activeTasks": task_manager.active_count(),
                })
            elif self.path == "/status" or self.path == "/pair-info":
                self._send(200, {
                    "ok": True,
                    "os": platform.system(),
                    "deviceName": resolved_name,
                    "version": VERSION,
                    "approvedRootName": approved_root.resolve().name,
                    "allowedApps": sorted(ALLOWED_APP_CANDIDATES.keys()),
                    "allowedChecks": sorted(ALLOWED_CHECKS.keys()),
                    "activeTasks": task_manager.active_count(),
                    "connectedClients": state["connectedClients"],
                })
            elif self.path == "/tasks":
                self._send(200, {"ok": True, "tasks": task_manager.list_tasks()})
            elif self.path.startswith("/tasks/"):
                task_id = self.path.split("/tasks/", 1)[1].strip("/")
                task = task_manager.get_task(task_id)
                if task:
                    self._send(200, {"ok": True, "task": task})
                else:
                    self._send(404, {"error": "Task not found."})
            else:
                self._send(404, {"error": "Not found"})

        def do_POST(self) -> None:  # noqa: N802
            if not self._authorized():
                return
            payload = self._read_json()
            if self.path == "/list-files":
                code, resp = list_safe_files(approved_root, str(payload.get("dir", "")))
                self._send(code, resp)
            elif self.path == "/read-file":
                code, resp = read_safe_file(approved_root, str(payload.get("path", "")))
                self._send(code, resp)
            elif self.path == "/write-file":
                code, resp = write_safe_file(approved_root, str(payload.get("path", "")), str(payload.get("content", "")))
                self._send(code, resp)
            elif self.path == "/open-app":
                code, resp = open_allowlisted_app(str(payload.get("app", "")))
                self._send(code, resp)
            elif self.path == "/open-url":
                safe = sanitize_open_url(str(payload.get("url", "")))
                if not safe:
                    self._send(400, {"error": "Only valid http:// or https:// URLs are allowed."})
                else:
                    opened = webbrowser.open(safe)
                    self._send(200 if opened else 500, {"ok": opened, "url": safe})
            elif self.path == "/run-check":
                code, resp = run_allowlisted_check(approved_root, str(payload.get("check", "")))
                self._send(code, resp)
            elif self.path == "/tasks/start":
                code, resp = task_manager.start_task(str(payload.get("check", "")))
                self._send(code, resp)
            elif self.path.startswith("/tasks/") and self.path.endswith("/cancel"):
                task_id = self.path.split("/tasks/", 1)[1].rsplit("/cancel", 1)[0].strip("/")
                code, resp = task_manager.cancel_task(task_id)
                self._send(code, resp)
            elif self.path == "/disconnect":
                state["connectedClients"] = 0
                self._send(200, {"ok": True, "disconnected": True})
            else:
                self._send(404, {"error": "Not found"})

    return KrishnaDesktopHandler


def main() -> None:
    parser = argparse.ArgumentParser(description="KRISHNA AI Desktop Agent v3.2.0")
    parser.add_argument("--port", type=int, default=int(os.environ.get("KRISHNA_AGENT_PORT", "8787")))
    parser.add_argument("--root", default=os.environ.get("KRISHNA_APPROVED_ROOT", os.getcwd()))
    parser.add_argument("--auto-token", action="store_true", help="Generate a fresh random pairing token on launch")
    args = parser.parse_args()

    token = os.environ.get("KRISHNA_PAIRING_TOKEN", "").strip()
    if not token and args.auto_token:
        token = secrets.token_urlsafe(24)
    if len(token) < 12:
        raise SystemExit("Refusing to start: set KRISHNA_PAIRING_TOKEN (>= 12 chars) or pass --auto-token.")

    root = Path(args.root)
    if not root.exists() or not root.is_dir():
        raise SystemExit(f"Invalid approved root: {root}")

    device_name = platform.node() or "KRISHNA-PC"
    pair_payload = json.dumps({"url": f"http://127.0.0.1:{args.port}", "token": token, "deviceName": device_name})
    server = ThreadingHTTPServer(("127.0.0.1", args.port), make_handler(token, root, device_name))
    print(f"KRISHNA AI Desktop Agent v{VERSION} listening on http://127.0.0.1:{args.port}")
    print(f"Dashboard: http://127.0.0.1:{args.port}/dashboard")
    print(f"Approved Root: {root.resolve()}")
    print("\n--- PAIRING JSON (paste into KRISHNA AI Android -> More -> Desktop) ---")
    print(pair_payload)
    print("---------------------------------------------------------------------\n")
    server.serve_forever()


if __name__ == "__main__":
    main()
