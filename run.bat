@echo off
REM ============================================================
REM  ParkAR - build, install and start the app on a USB phone.
REM  Double-click this file, or run "run.bat" in a terminal.
REM  Phone: USB debugging ON, accept the "Allow USB debugging?" prompt.
REM ============================================================
setlocal
cd /d "%~dp0"

REM Use the JDK bundled with Android Studio if it exists.
if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" (
    set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
)

REM Find adb from the Android SDK.
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not exist "%ADB%" (
    echo [ERREUR] adb introuvable. Installez "Android SDK Platform-Tools" depuis Android Studio.
    goto :fail
)

REM Check that a phone is connected.
"%ADB%" start-server >nul 2>&1
"%ADB%" get-state >nul 2>&1
if errorlevel 1 (
    echo [ERREUR] Aucun telephone detecte. Branchez-le en USB, activez le debogage USB
    echo          et acceptez l'autorisation sur le telephone.
    "%ADB%" devices
    goto :fail
)

echo === Compilation et installation de ParkAR... ===
call gradlew.bat installRelease
if errorlevel 1 (
    echo [ERREUR] La compilation ou l'installation a echoue. Voir les messages ci-dessus.
    goto :fail
)

echo === Lancement de l'application ===
"%ADB%" shell am start -n com.parkar.app/.MainActivity
if errorlevel 1 goto :fail

echo.
echo ParkAR est lance sur le telephone.
pause
exit /b 0

:fail
echo.
pause
exit /b 1
