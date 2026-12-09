$ErrorActionPreference = "Continue"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Starting FINVIEW Financial Decision Intelligence Platform..." -ForegroundColor Cyan

# 1. Attempt to start HiGHS Linear Programming Optimization Microservice on port 8000
$PythonExe = Join-Path $Root "optimization-service\.venv\Scripts\python.exe"
$HighsProc = $null

$PythonRunnable = $false
if (Test-Path $PythonExe) {
    try {
        $testOut = & $PythonExe -c "import uvicorn" 2>&1
        if ($LASTEXITCODE -eq 0) {
            $PythonRunnable = $true
        }
    } catch {}
}

if (-not $PythonRunnable) {
    # Check for py or python in PATH that can actually run uvicorn
    $SysPython = Get-Command python -ErrorAction SilentlyContinue
    if ($SysPython) {
        try {
            $testOut = & $SysPython.Source -c "import uvicorn" 2>&1
            if ($LASTEXITCODE -eq 0) {
                $PythonExe = $SysPython.Source
                $PythonRunnable = $true
            }
        } catch {}
    }
}

if ($PythonRunnable) {
    Write-Host "Launching HiGHS Solver Service (http://127.0.0.1:8000)..." -ForegroundColor Green
    try {
        $HighsProc = Start-Process -FilePath $PythonExe `
            -ArgumentList "-m", "uvicorn", "main:app", "--host", "127.0.0.1", "--port", "8000" `
            -WorkingDirectory (Join-Path $Root "optimization-service") `
            -PassThru
    } catch {
        Write-Host "Warning: Could not start HiGHS Solver microservice ($($_.Exception.Message))." -ForegroundColor Yellow
    }
} else {
    Write-Host "Notice: HiGHS Python microservice environment not ready. FinView will start with native heuristic fallback solver." -ForegroundColor Yellow
}

try {
    Start-Sleep -Seconds 2
    Write-Host "Launching Unified FinView Server (http://localhost:8080)..." -ForegroundColor Green
    Set-Location (Join-Path $Root "backend")

    $PrebuiltJar = Join-Path $Root "backend\target\finview-platform-1.0.0.jar"
    $StaticIndex = Join-Path $Root "backend\src\main\resources\static\index.html"
    if (Test-Path $PrebuiltJar) {
        if ((Test-Path $StaticIndex) -and ((Get-Item $StaticIndex).LastWriteTime -gt (Get-Item $PrebuiltJar).LastWriteTime)) {
            Write-Host "Notice: Static frontend assets are newer than pre-built JAR. Repackaging backend..." -ForegroundColor Yellow
            if (Test-Path ".\mvnw.cmd") {
                .\mvnw.cmd package -DskipTests
            } elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
                mvn package -DskipTests
            }
        }
        Write-Host "Starting pre-built package: $PrebuiltJar" -ForegroundColor Cyan
        java -jar $PrebuiltJar
    } elseif (Test-Path ".\mvnw.cmd") {
        .\mvnw.cmd spring-boot:run
    } elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
        mvn spring-boot:run
    } else {
        throw "Neither target jar, mvnw.cmd, nor mvn command found."
    }
}
finally {
    if ($HighsProc -and -not $HighsProc.HasExited) {
        Write-Host "Stopping HiGHS Solver Service..." -ForegroundColor Yellow
        Stop-Process -Id $HighsProc.Id -Force -ErrorAction SilentlyContinue
    }
}

