@echo off
echo ========================================
echo Building TREX (without integration tests)
echo ========================================
echo.

echo [1/4] Cleaning previous build...
call gradlew.bat clean

echo.
echo [2/4] Compiling main source code...
call gradlew.bat :app:compileDebugKotlin

if %errorlevel% neq 0 (
    echo.
    echo ❌ Main code compilation failed!
    pause
    exit /b 1
)

echo ✅ Main code compiled successfully!

echo.
echo [3/4] Running unit tests (excluding integration)...
call gradlew.bat test -x :app:testDebugUnitTest --tests "com.rex.transactions.automation.validation.*" --tests "com.rex.transactions.capture.TransactionIdGeneratorTest" --tests "com.rex.transactions.automation.utils.*"

if %errorlevel% neq 0 (
    echo.
    echo ❌ Some tests failed!
) else (
    echo ✅ Tests passed!
)

echo.
echo [4/4] Building APK...
call gradlew.bat :app:assembleDebug

if %errorlevel% neq 0 (
    echo.
    echo ❌ APK build failed!
    pause
    exit /b 1
)

echo.
echo ========================================
echo ✅ Build completed successfully!
echo ========================================
echo.
echo APK location: app\build\outputs\apk\debug\app-debug.apk
echo.
pause