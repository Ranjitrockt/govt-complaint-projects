@echo off
setlocal
cd /d "%~dp0complaintSystem"
set "SPRING_PROFILES_ACTIVE=demo"
echo After startup, open http://127.0.0.1:8080 in your browser.
call mvnw.cmd spring-boot:run
pause
