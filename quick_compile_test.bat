@echo off
echo ========================================
echo Quick Compile Test for TREX
echo ========================================
echo.

echo [1/3] Cleaning...
call gradlew.bat clean

echo.
echo [2/3] Compiling main source code...
call gradlew.bat :app:compileDebugKotlin

echo.
echo [3/3] Compiling unit tests (without integration tests)...
call gradlew.bat :app:compileDebugUnitTestKotlin --exclude-task :app:kaptDebugUnitTestKotlin

echo.
echo ========================================
echo Compilation test completed!
echo ========================================
pause