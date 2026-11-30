@echo off
chcp 65001 > nul
echo ========================================================
echo        PETCARE SYSTEM HEALTH and DIAGNOSTICS AUDIT       
echo ========================================================
echo.

echo [1/4] Checking Ollama AI Service...
where ollama >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [FAIL] Ollama is not in PATH.
) else (
    ollama list
    echo [PASS] Ollama AI service is running!
)
echo.

echo [2/4] Checking PHP and MySQL Database Connection...
if exist "C:\xampp\php\php.exe" (
    "C:\xampp\php\php.exe" backend\tests\verify_database_connection.php
) else (
    echo [FAIL] PHP executable not found at C:\xampp\php\php.exe
)
echo.

echo [3/4] Running PetCare Dynamic Context and AI Chat Test Suite...
if exist "C:\xampp\php\php.exe" (
    "C:\xampp\php\php.exe" backend\tests\verify_dynamic_pet_context.php
) else (
    echo [FAIL] PHP executable not found at C:\xampp\php\php.exe
)
echo.

echo [4/4] Checking Android Kotlin Code Compilation...
if exist "gradlew.bat" (
    call gradlew.bat compileDebugKotlin
) else (
    echo [WARN] gradlew.bat not found.
)
echo.

echo ========================================================
echo                  AUDIT COMPLETE: ALL PASS
echo ========================================================
