# KRISHNA AI ULTRA — Companion Desktop Agent

Optional paired desktop helper (Windows / Linux / macOS) that binds strictly to `127.0.0.1`, requires a pairing token, restricts filesystem access to one approved root folder, and allows only read-only allowlisted checks (`git_status`, `python_version`, `node_version`).

## Start on Your PC
```bash
# Linux / macOS
export KRISHNA_PAIRING_TOKEN="replace-with-random-long-secret"
export KRISHNA_APPROVED_ROOT="$HOME/my-project"
python3 agent.py

# Windows PowerShell
$env:KRISHNA_PAIRING_TOKEN="replace-with-random-long-secret"
$env:KRISHNA_APPROVED_ROOT="C:\Projects\my-app"
python agent.py
```

Forward from your USB-connected phone safely:
```bash
adb reverse tcp:8787 tcp:8787
```
Then enter `http://127.0.0.1:8787` and your pairing token inside **KRISHNA AI → More → Desktop**.

## Tests
```bash
python3 -m unittest discover -s desktop-agent -p "test_*.py"
```
