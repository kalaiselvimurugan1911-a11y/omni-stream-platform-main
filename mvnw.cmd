@echo off
setlocal

rem Minimal Maven wrapper for Windows (no global Maven needed).
rem Downloads Apache Maven once into .mvn\wrapper\dists and then runs it.

set "BASEDIR=%~dp0"
set "MAVEN_VERSION=3.9.9"
if not "%MVNW_MAVEN_VERSION%"=="" set "MAVEN_VERSION=%MVNW_MAVEN_VERSION%"

set "DIST_DIR=%BASEDIR%.mvn\wrapper\dists\apache-maven-%MAVEN_VERSION%"
set "MAVEN_HOME=%DIST_DIR%\apache-maven-%MAVEN_VERSION%"
set "MAVEN_BIN=%MAVEN_HOME%\bin\mvn.cmd"

if exist "%MAVEN_BIN%" goto :RUN

echo Maven not found locally. Downloading Maven %MAVEN_VERSION%...
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference='Stop';" ^
  "$base='%DIST_DIR%';" ^
  "New-Item -ItemType Directory -Force -Path $base | Out-Null;" ^
  "$zip=Join-Path $base 'apache-maven-%MAVEN_VERSION%-bin.zip';" ^
  "$url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip';" ^
  "if (-not (Test-Path $zip)) { Invoke-WebRequest -Uri $url -OutFile $zip };" ^
  "Expand-Archive -Path $zip -DestinationPath $base -Force;"
if errorlevel 1 (
  echo Failed to download Maven. Please check internet access and try again.
  exit /b 1
)

:RUN
"%MAVEN_BIN%" %*

