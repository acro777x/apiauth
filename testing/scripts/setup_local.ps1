# Reproduce the local lab environment from scratch (Windows/PowerShell).
# Idempotent: safe to re-run. Creates client/.venv, installs pinned deps,
# fetches portable Maven 3.9.9 into %TEMP%\opencode if missing. Starts NOTHING.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Write-Host "== api-auth local setup (root: $root)"

# 1. Python toolbox (venv) + pinned dependencies
$venvPy = Join-Path $root "client\.venv\Scripts\python.exe"
if (-not (Test-Path $venvPy)) {
    Write-Host "[1/3] Creating Python venv in client\.venv ..."
    python -m venv (Join-Path $root "client\.venv")
} else { Write-Host "[1/3] venv already exists" }
& $venvPy -m pip install -q -r (Join-Path $root "client\requirements.txt")
Write-Host "[1/3] Dependencies installed (jwcrypto, cryptography, websocket-client, requests, pytest)"

# 2. Portable Maven (no system install)
$mvn = Join-Path $env:TEMP "opencode\apache-maven-3.9.9\bin\mvn.cmd"
if (-not (Test-Path $mvn)) {
    Write-Host "[2/3] Downloading portable Maven 3.9.9 ..."
    $zip = Join-Path $env:TEMP "opencode\maven399.zip"
    Invoke-WebRequest -Uri "https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath (Join-Path $env:TEMP "opencode") -Force
} else { Write-Host "[2/3] Portable Maven already present" }
Write-Host "      Maven: $mvn"
Write-Host "      (Alternative: install system Maven or Docker, then use docker compose up -d)"

# 3. Self-check
Write-Host "[3/3] Running Python tests ..."
& $venvPy -m pytest (Join-Path $root "client\tests") -q
if ($LASTEXITCODE -ne 0) { throw "pytest failed - see output above" }
Write-Host ""
Write-Host "SETUP OK. Next (see docs\ENVIRONMENT_EXPLAINED.md Step D):"
Write-Host "  1) Start lab issuer (smoke):  & `"$venvPy`" `"$root\tools\lab_issuer.py`" --port 18081"
Write-Host "  2) Build app:                 & `"$mvn`" -f `"$root\app\pom.xml`" package -DskipTests"
Write-Host "  3) Set JWT_*/DPOP_ENABLED env vars (README), run the jar, then valid_controls.py FIRST."
