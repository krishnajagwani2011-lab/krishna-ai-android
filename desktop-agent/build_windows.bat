@echo off
REM Build standalone Windows executable KRISHNA-Desktop-Agent.exe using PyInstaller
where python >nul 2>nul
if errorlevel 1 (
  echo Python 3 is required on Windows. Install from https://www.python.org/
  exit /b 1
)
python -m pip install --upgrade pip pyinstaller
python -m PyInstaller --onefile --name KRISHNA-Desktop-Agent agent.py
echo.
echo Built: dist\KRISHNA-Desktop-Agent.exe
echo Run:   dist\KRISHNA-Desktop-Agent.exe --auto-token --root "C:\Path\To\Your\Project"
pause
