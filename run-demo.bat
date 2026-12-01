@echo off
chcp 65001 >nul
cd /d "%~dp0"
set JAVA_HOME=C:\Program Files\Java\jdk-23

echo Starting fandazi demo mode (H2 in-memory, no password needed)...
echo.
echo Once started, open these URLs in browser:
echo   http://localhost:8080/api/dev/token?userId=2
echo   http://localhost:8080/swagger-ui.html
echo.
echo Press Ctrl+C to stop.
echo.

call .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
pause
