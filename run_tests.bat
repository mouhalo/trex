@echo off
echo ========================================
echo Running TREX Unit Tests
echo ========================================
echo.

echo [1/4] Cleaning previous test results...
call gradlew.bat clean

echo.
echo [2/4] Running unit tests...
call gradlew.bat test

echo.
echo [3/4] Running specific test classes for our fixes...
echo.
echo Testing TransactionValidator...
call gradlew.bat :app:testDebugUnitTest --tests "com.rex.transactions.automation.validation.TransactionValidatorTest"

echo.
echo Testing TransactionIdGenerator...
call gradlew.bat :app:testDebugUnitTest --tests "com.rex.transactions.capture.TransactionIdGeneratorTest"

echo.
echo Testing RetryUtils...
call gradlew.bat :app:testDebugUnitTest --tests "com.rex.transactions.automation.utils.RetryUtilsTest"

echo.
echo [4/4] Generating test report...
echo Test results available at:
echo app\build\reports\tests\testDebugUnitTest\index.html

echo.
echo ========================================
echo Test execution completed!
echo ========================================
pause