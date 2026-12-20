@echo off
setlocal
set "APP_HOME=%~dp0"
set "GRADLE_VERSION=8.7"
set "DIST_ROOT=%APP_HOME%.gradle-dist"
set "DIST_DIR=%DIST_ROOT%\gradle-%GRADLE_VERSION%"

where gradle >nul 2>nul
if not errorlevel 1 (
  gradle %*
  exit /b %ERRORLEVEL%
)

if exist "%DIST_DIR%\bin\gradle.bat" goto run_local

where powershell.exe >nul 2>nul
if errorlevel 1 (
  echo Gradle is not installed and PowerShell is unavailable.
  exit /b 1
)

echo Downloading Gradle %GRADLE_VERSION%...
set "GRADLE_URL=https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip"
set "GRADLE_ZIP=%DIST_ROOT%\gradle-%GRADLE_VERSION%-bin.zip"
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; New-Item -ItemType Directory -Force -Path $env:DIST_ROOT | Out-Null; Invoke-WebRequest -Uri $env:GRADLE_URL -OutFile $env:GRADLE_ZIP -UseBasicParsing; Expand-Archive -Path $env:GRADLE_ZIP -DestinationPath $env:DIST_ROOT -Force"
if errorlevel 1 (
  echo Failed to download or extract Gradle %GRADLE_VERSION%.
  exit /b 1
)

:run_local
call "%DIST_DIR%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
