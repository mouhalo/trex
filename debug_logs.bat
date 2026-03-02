@echo off
echo 📱 TREX Debug Logs Monitor
echo ========================
echo.
echo Filtering logs for TREX, Accessibility, and Crashes...
echo Press Ctrl+C to stop
echo.

adb logcat -c
adb logcat | findstr /I "TREX AutomationService AccessibilityService rex.transactions AndroidRuntime FATAL crash"
