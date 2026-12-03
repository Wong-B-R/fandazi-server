@echo off
cd /d "%~dp0"
set PYTHONUTF8=1
python scripts\local.py start --skip-build
if errorlevel 1 pause
