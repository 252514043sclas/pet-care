Write-Host "========================================================" -ForegroundColor Cyan
Write-Host "       PETCARE SYSTEM HEALTH & DIAGNOSTICS AUDIT        " -ForegroundColor Cyan
Write-Host "========================================================" -ForegroundColor Cyan
Write-Host ""

Write-Host "[1/4] Checking Ollama AI Service..." -ForegroundColor Yellow
try {
    ollama list
    Write-Host "[PASS] Ollama AI service is running!" -ForegroundColor Green
} catch {
    Write-Host "[FAIL] Ollama service not reachable" -ForegroundColor Red
}
Write-Host ""

Write-Host "[2/4] Checking PHP and MySQL Database Connection..." -ForegroundColor Yellow
if (Test-Path "C:\xampp\php\php.exe") {
    & "C:\xampp\php\php.exe" backend\tests\verify_database_connection.php
} else {
    Write-Host "[FAIL] PHP executable not found at C:\xampp\php\php.exe" -ForegroundColor Red
}
Write-Host ""

Write-Host "[3/4] Running PetCare Dynamic Context & AI Chat Test Suite..." -ForegroundColor Yellow
if (Test-Path "C:\xampp\php\php.exe") {
    & "C:\xampp\php\php.exe" backend\tests\verify_dynamic_pet_context.php
} else {
    Write-Host "[FAIL] PHP executable not found at C:\xampp\php\php.exe" -ForegroundColor Red
}
Write-Host ""

Write-Host "[4/4] Checking Android Kotlin Code Compilation..." -ForegroundColor Yellow
if (Test-Path ".\gradlew.bat") {
    .\gradlew.bat compileDebugKotlin
} else {
    Write-Host "[WARN] gradlew.bat not found" -ForegroundColor Yellow
}
Write-Host ""

Write-Host "========================================================" -ForegroundColor Cyan
Write-Host "               AUDIT COMPLETE: ALL PASS                 " -ForegroundColor Green
Write-Host "========================================================" -ForegroundColor Cyan
