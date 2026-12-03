@echo off
cd /d "%~dp0"
set PYTHONUTF8=1
python scripts\local.py stop
if errorlevel 1 pause
