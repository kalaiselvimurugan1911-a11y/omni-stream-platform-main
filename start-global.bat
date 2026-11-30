@echo off
setlocal EnableDelayedExpansion

title Combined Streaming System - Global Access Launcher

echo.
echo  ==============================================================
echo   Combined Streaming System - Global Access Launcher
echo   Live Broadcast + Multicast Portal with public HTTPS access
echo  ==============================================================
echo.

echo  [1/3] Starting Spring Boot server on port 8080 using dev profile...
echo        This may take 30-60 seconds on first run.
echo.

start "CombinedStreaming-Server" /min cmd /k "cd /d "%~dp0" && call mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev"

echo  [2/3] Waiting for server to be ready...
set /a TRIES=0
:WAIT_LOOP
    set /a TRIES+=1
    if !TRIES! GTR 120 (
        echo.
        echo  ERROR: Server did not start within 120 seconds.
        echo  Check the CombinedStreaming-Server window for errors.
        pause
        exit /b 1
    )

    netstat -an 2>nul | find "0.0.0.0:8080" >nul 2>&1
    if !ERRORLEVEL! EQU 0 goto SERVER_READY
    netstat -an 2>nul | find "127.0.0.1:8080" >nul 2>&1
    if !ERRORLEVEL! EQU 0 goto SERVER_READY
    netstat -an 2>nul | find "[::]:8080" >nul 2>&1
    if !ERRORLEVEL! EQU 0 goto SERVER_READY

    <nul set /p=.
    timeout /t 2 /nobreak >nul 2>&1
    goto WAIT_LOOP

:SERVER_READY
echo.
echo.
echo  ✓ Server is running on http://localhost:8080
echo.
echo    Local routes:
echo      Home              : http://localhost:8080/
echo      Broadcast         : http://localhost:8080/broadcast
echo      Multicast Portal  : http://localhost:8080/multicast
echo.

echo  [3/3] Creating public HTTPS tunnel via localhost.run...
echo.
echo  Wait for the public URL to appear below.
echo  Use that URL like this:
echo    Public Home             : https://XXXXXX.lhr.life/
echo    Public Broadcast        : https://XXXXXX.lhr.life/broadcast
echo    Public Multicast Portal : https://XXXXXX.lhr.life/multicast
echo.
echo  For live streaming:
echo    1. Open the public /broadcast page
echo    2. Start Broadcast
echo    3. Share the generated /watch/stream-XXXX link
echo.
echo  For admin portal:
echo    1. Open the public /multicast page
echo    2. Login as admin or user
echo.
echo  IMPORTANT:
echo    Do NOT use http://localhost:8080 for phone sharing or QR scan.
echo    Wait for the public https://... URL below and open that URL only.
echo.

ssh -o StrictHostKeyChecking=no ^
    -o ServerAliveInterval=30 ^
    -o ServerAliveCountMax=3 ^
    -R 80:localhost:8080 ^
    nokey@localhost.run

echo.
echo  Tunnel closed. The local server may still be running in the background.
pause
