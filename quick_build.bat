@echo off
echo 🛠️ TREX Quick Build & Debug
echo ==========================
echo.

echo 🧹 Cleaning project...
call gradlew clean

echo.
echo 🔨 Building APK...
call gradlew assembleDebug
if %ERRORLEVEL% NEQ 0 (
    echo ❌ Build failed!
    pause
    exit /b 1
)

echo.
echo 📱 Installing APK...
adb install -r app\build\outputs\apk\debug\app-debug.apk
if %ERRORLEVEL% NEQ 0 (
    echo ❌ Installation failed!
    pause
    exit /b 1
)

echo.
echo 🚀 Launching app...
adb shell am start -n com.rex.transactions.debug/com.rex.transactions.presentation.ui.main.MainActivity

echo.
echo 🔧 Activation automatique du service d'accessibilite...
adb shell settings put secure enabled_accessibility_services com.rex.transactions.debug/com.rex.transactions.automation.service.AutomationAccessibilityService
adb shell settings put secure accessibility_enabled 1

echo.
echo ✅ Done! Check device for TREX app
echo.
echo 📋 Monitor logs with: debug_logs.bat
echo.
pause
