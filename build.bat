@echo off
setlocal EnableExtensions
cd /d "%~dp0"
title Metro Launcher v1.2 - build APK

echo ============================================
echo   Metro Launcher - version 1.2 - build APK
echo ============================================
echo.

rem Build tools live on the same drive as this folder (no spaces in the path)
set "TOOLS=%~d0\android-build-tools"
set "JDK=%TOOLS%\jdk17"
set "SDK=%TOOLS%\sdk"
if not exist "%TOOLS%" mkdir "%TOOLS%"

where curl >nul 2>nul
if errorlevel 1 (
  echo [X] curl.exe was not found. Windows 10/11 normally has it.
  goto :fail
)

rem ---------- 1) Java 17 (portable, downloaded once) ----------
if exist "%JDK%\bin\java.exe" goto :java_ok
echo [1/3] Downloading Java 17 (about 190 MB, only the first time)...
curl -L --fail -o "%TOOLS%\jdk.zip" "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
if errorlevel 1 goto :fail
echo        Unpacking Java...
if exist "%TOOLS%\jdk_tmp" rmdir /s /q "%TOOLS%\jdk_tmp"
powershell -NoProfile -Command "Expand-Archive -LiteralPath '%TOOLS%\jdk.zip' -DestinationPath '%TOOLS%\jdk_tmp' -Force; $d = Get-ChildItem '%TOOLS%\jdk_tmp' -Directory | Select-Object -First 1; Move-Item $d.FullName '%JDK%'"
if not exist "%JDK%\bin\java.exe" goto :fail
rmdir /s /q "%TOOLS%\jdk_tmp" 2>nul
del "%TOOLS%\jdk.zip" 2>nul
:java_ok
set "JAVA_HOME=%JDK%"
set "PATH=%JDK%\bin;%PATH%"
echo [OK] Java 17

rem ---------- 2) Android SDK (downloaded once) ----------
set "SDKM=%SDK%\cmdline-tools\latest\bin\sdkmanager.bat"
if exist "%SDKM%" goto :sdk_tools_ok
echo [2/3] Downloading Android SDK tools (about 150 MB, only the first time)...
curl -L --fail -o "%TOOLS%\cmdtools.zip" "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
if errorlevel 1 goto :fail
if not exist "%SDK%\cmdline-tools" mkdir "%SDK%\cmdline-tools"
if exist "%SDK%\cmdline-tools\tmp" rmdir /s /q "%SDK%\cmdline-tools\tmp"
powershell -NoProfile -Command "Expand-Archive -LiteralPath '%TOOLS%\cmdtools.zip' -DestinationPath '%SDK%\cmdline-tools\tmp' -Force; Move-Item '%SDK%\cmdline-tools\tmp\cmdline-tools' '%SDK%\cmdline-tools\latest'"
rmdir /s /q "%SDK%\cmdline-tools\tmp" 2>nul
del "%TOOLS%\cmdtools.zip" 2>nul
if not exist "%SDKM%" goto :fail
:sdk_tools_ok
if exist "%SDK%\platforms\android-34\android.jar" if exist "%SDK%\build-tools\34.0.0" goto :sdk_ok
echo        Installing Android 14 platform + build tools...
(for /l %%i in (1,1,30) do @echo y) | "%SDKM%" --sdk_root="%SDK%" --licenses >nul
call "%SDKM%" --sdk_root="%SDK%" "platforms;android-34" "build-tools;34.0.0" "platform-tools"
if errorlevel 1 goto :fail
:sdk_ok
echo [OK] Android SDK

set "SDKF=%SDK:\=/%"
> local.properties echo sdk.dir=%SDKF%

rem ---------- 3) Build ----------
echo [3/3] Building the APK (the first build downloads Gradle, takes a few minutes)...
call gradlew.bat assembleRelease --no-daemon
if errorlevel 1 goto :fail

copy /y "app\build\outputs\apk\release\app-release.apk" "MetroLauncher-v1.2.apk" >nul
echo.
echo ============================================
echo   DONE:  MetroLauncher-v1.2.apk
echo   Copy it to the LG V60 and install it.
echo ============================================
pause
exit /b 0

:fail
echo.
echo [X] Build failed. Take a photo of the messages above and send it to Claude.
pause
exit /b 1
