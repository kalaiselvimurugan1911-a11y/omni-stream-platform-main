@echo off
setlocal EnableDelayedExpansion

title Combined Streaming System - Local LAN Launcher

echo.
echo  ==============================================================
echo   Combined Streaming System - Local LAN Access Launcher
echo   Live Broadcast + Multicast Portal (Local Network Mode)
echo  ==============================================================
echo.

:: Detect local IPv4 address
set "LOCAL_IP=127.0.0.1"
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /i "IPv4"') do (
    set "temp_ip=%%a"
    :: Strip leading space
    set "temp_ip=!temp_ip:~1!"
    :: Filter out common local-link and loopback addresses
    echo !temp_ip! | findstr /v "169.254." >nul
    if !errorlevel! equ 0 (
        set "LOCAL_IP=!temp_ip!"
    )
)

echo  [1/3] Detected Local IP Address: !LOCAL_IP!
echo.
echo  [2/3] Starting Spring Boot server on port 8080 using dev profile...
echo        This will use the built-in database (no MySQL required).
echo.

start "CombinedStreaming-Server" /min cmd /k "cd /d "%~dp0" && call mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev"

echo  Waiting for the local server to start...
set /a TRIES=0
:WAIT_LOOP
    set /a TRIES+=1
    if !TRIES! GTR 60 (
        echo.
        echo  ERROR: Server did not start within 60 seconds.
        echo  Please check the "CombinedStreaming-Server" command prompt window for errors.
        pause
        exit /b 1
    )
    netstat -an 2>nul | find "8080" >nul 2>&1
    if !errorlevel! equ 0 goto SERVER_READY

    <nul set /p=.
    timeout /t 2 /nobreak >nul 2>&1
    goto WAIT_LOOP

:SERVER_READY
echo.
echo.
echo  ✓ Server is running successfully on port 8080!
echo.
echo  [3/3] Opening the broadcaster page in your default browser...
echo.
echo  ==============================================================
echo   HOW TO STREAM AND WATCH ON YOUR LOCAL LAN:
echo.
echo   1. Broadcaster (You):
echo      Open this page to start broadcasting:
echo      http://localhost:8080/broadcast
echo.
echo   2. Viewers (Your friends on the same Wi-Fi / Hotspot):
echo      Open this link on their mobiles or laptops:
echo      http://!LOCAL_IP!:8080/
echo      (Then enter your Stream ID to watch)
echo  ==============================================================
echo.

start http://localhost:8080/broadcast

pause
