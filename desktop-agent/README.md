# KRISHNA AI ULTRA v3.2.0 — Windows / Cross-Platform Desktop Agent

Secure paired companion helper linking your **Android KRISHNA AI app** to your **Windows PC** (or Linux/macOS machine).
- Binds strictly to `127.0.0.1` by default (zero unauthenticated exposure).
- Requires a strong Bearer pairing token (`KRISHNA_PAIRING_TOKEN` or `--auto-token`).
- Sandboxes file listing/read/write inside `KRISHNA_APPROVED_ROOT` (blocks path traversal and secret/binary files).
- Allows only allowlisted apps (`android_studio`, `vscode`, `chrome`, `explorer`, `notepad`, `terminal`, `calculator`) and non-destructive project checks (`git_status`, `git_diff_stat`, `gradle_test_debug`, `gradle_assemble_debug`, `npm_test`, `python_unittest`, `python_version`, `node_version`).
- Real async task runner with live progress polling and remote cancel.

## Run on Windows
1. Download `KRISHNA-Desktop-Agent.exe` from GitHub Actions (`Windows Desktop Agent` workflow artifact) **or** run from source:
```powershell
python agent.py --auto-token --root "C:\Projects\my-app"
```
2. Forward USB connection safely from PC to Android phone:
```powershell
adb reverse tcp:8787 tcp:8787
```
*(Or expose through an authenticated HTTPS tunnel such as Tailscale / Cloudflare Tunnel.)*
3. Copy the printed **Pairing JSON** into **KRISHNA AI Android → More → Desktop → Paste Pairing JSON**.
4. Open `http://127.0.0.1:8787/dashboard` on your PC for local status.

## Build `.exe` Locally on Windows
Double-click `build_windows.bat` (installs PyInstaller and outputs `dist\KRISHNA-Desktop-Agent.exe`).

## Run Tests
```bash
python3 -m unittest discover -s desktop-agent -p "test_*.py"
```
