@echo off
title Combined Streaming System
echo.
echo ========================================================
echo Starting Combined Streaming System (Fast Direct Run)
echo ========================================================
echo.

java -jar target\combined-streaming-system-1.0.0.jar --spring.profiles.active=dev

pause
