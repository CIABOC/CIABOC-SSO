<#
.SYNOPSIS
  Starts the CIABOC Single Sign-On and the reception application on this PC, connected through their ports.

.DESCRIPTION
  SSO                http://localhost:9000    in Docker
  Reception          http://localhost:5173    in a window of its own
  Reception server   http://localhost:8090    in a window of its own
  Databases          ports 5434 (SSO) and 5435 (reception), in Docker, separate from any other database on this PC

  Needs Docker Desktop, JDK 21, Maven and Node. The first start writes the settings files (.env) with random secrets
  and shows the password of the first administrator. Running it again is safe and also updates the SSO.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File start-local.ps1
  powershell -ExecutionPolicy Bypass -File start-local.ps1 -SsoOnly
  powershell -ExecutionPolicy Bypass -File start-local.ps1 -Stop
#>
param(
    # Folder with the reception application, version with the SSO
    [string]$Reception = (Join-Path $env:USERPROFILE 'Documents\CIABOC\RM-VM_sso'),
    # Only the SSO, without the reception
    [switch]$SsoOnly,
    # Stops the parts that run in Docker. The data is kept.
    [switch]$Stop
)

$ErrorActionPreference = 'Stop'
# Unchanged files then give an unchanged image, so starting again does not restart the SSO and sign everybody out.
$env:BUILDX_NO_DEFAULT_ATTESTATIONS = '1'

function Write-Step([string]$Text) { Write-Host "`n== $Text" -ForegroundColor Cyan }

function Exit-With([string]$Text) {
    Write-Host "`n$Text" -ForegroundColor Red
    exit 1
}

function New-Secret([int]$Length) {
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
    $bytes = New-Object byte[] $Length
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $alphabet[$_ % $alphabet.Length] })
}

function New-Password {
    do { $password = New-Secret 14 } until ($password -match '[0-9]' -and $password -match '[A-Za-z]' -and $password -notmatch 'admin')
    $password
}

function Get-Setting([string]$File, [string]$Name) {
    $line = Get-Content $File | Where-Object { $_ -like "$Name=*" } | Select-Object -Last 1
    if ($line) { $line.Substring($Name.Length + 1).Trim() }
}

# Without a byte order mark, which the programs reading these files would take for part of the first line.
function Write-Settings([string]$File, [string[]]$Lines) {
    [System.IO.File]::WriteAllText($File, ($Lines -join "`n") + "`n")
    Write-Host "Wrote $File"
}

function Invoke-Compose([string]$Folder, [string[]]$Arguments) {
    Push-Location $Folder
    try { & docker compose @Arguments } finally { Pop-Location }
    if ($LASTEXITCODE -ne 0) { Exit-With "Docker reported a problem (see above)." }
}

function Test-PortInUse([int]$Port) {
    [bool](Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue)
}

function Wait-Until([string]$Address, [string]$What, [int]$Seconds) {
    Write-Host "Waiting for $What ..."
    $end = (Get-Date).AddSeconds($Seconds)
    while ((Get-Date) -lt $end) {
        try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -Uri $Address | Out-Null; return } catch { Start-Sleep -Seconds 2 }
    }
    Exit-With "$What did not start. Its own window shows why."
}

foreach ($program in @('docker') + $(if ($SsoOnly -or $Stop) { @() } else { @('java', 'mvn', 'npm') })) {
    if (-not (Get-Command $program -ErrorAction SilentlyContinue)) { Exit-With "'$program' was not found on this PC." }
}
& cmd /c 'docker info >nul 2>nul'
if ($LASTEXITCODE -ne 0) { Exit-With 'Docker is not running. Start Docker Desktop, wait until it is ready, and try again.' }

$withReception = -not $SsoOnly
if ($withReception -and -not (Test-Path (Join-Path $Reception 'backend\src\main\java\lk\gov\ciaboc\vms\config\SsoConfig.java'))) {
    Exit-With "The reception application with the SSO was not found in $Reception.`nGive its folder with -Reception, or start only the SSO with -SsoOnly."
}

if ($Stop) {
    Invoke-Compose $PSScriptRoot @('stop')
    if ($withReception -and (Test-Path (Join-Path $Reception '.env'))) { Invoke-Compose $Reception @('stop', 'db') }
    Write-Host "`nStopped. If the two reception windows are still open, close them as well."
    exit 0
}

# ---------------------------------------------------------------- the SSO
Write-Step 'CIABOC Single Sign-On'
$settings = Join-Path $PSScriptRoot '.env'
if (-not (Test-Path $settings)) {
    Write-Settings $settings @(
        '# Written by start-local.ps1 for this PC. Every setting is explained in .env.example. Never commit this file.',
        'SSO_URL=http://localhost:9000',
        "DB_PASSWORD=$(New-Secret 40)",
        "SSO_SECRET_KEY=$(New-Secret 64)",
        'SSO_ADMIN_USERNAME=admin',
        "SSO_ADMIN_PASSWORD=$(New-Password)",
        'SSO_ADMIN_FULL_NAME=SSO Administrator',
        'RECEPTION_URL=http://localhost:5173',
        'RECEPTION_BACKEND_URL=http://host.docker.internal:8090',
        "RECEPTION_CLIENT_SECRET=$(New-Secret 48)")
}
Push-Location $PSScriptRoot
try { & docker compose build } finally { Pop-Location }
if ($LASTEXITCODE -ne 0) {
    # Building asks Docker's download server for updates, so it fails without internet. Starting does not need it.
    & cmd /c 'docker image inspect ciaboc-sso-v1:latest >nul 2>nul'
    if ($LASTEXITCODE -ne 0) { Exit-With 'The SSO could not be built (see above). The first start needs internet access.' }
    Write-Host "`nThe SSO could not be built (see above). Starting the version built last; newer changes are NOT in it." -ForegroundColor Yellow
}
Invoke-Compose $PSScriptRoot @('up', '-d', '--wait')

# ---------------------------------------------------------------- the reception
if ($withReception) {
    Write-Step 'Reception'
    foreach ($port in 8090, 5173) {
        if (Test-PortInUse $port) {
            Exit-With "Port $port is already in use, probably by a reception that is still running. Close it and try again."
        }
    }

    $clientSecret = Get-Setting $settings 'RECEPTION_CLIENT_SECRET'
    $databaseSettings = Join-Path $Reception '.env'
    if (-not (Test-Path $databaseSettings)) {
        Write-Settings $databaseSettings @(
            '# Written by start-local.ps1 of the SSO: a database of its own for this version. Never commit this file.',
            'COMPOSE_PROJECT_NAME=ciaboc-vms-sso',
            'DB_HOST_PORT=5435',
            "DB_PASSWORD=$(New-Secret 40)",
            'SSO_URL=http://localhost:9000',
            "SSO_CLIENT_SECRET=$clientSecret")
    }
    $backend = Join-Path $Reception 'backend'
    $backendSettings = Join-Path $backend '.env'
    if (-not (Test-Path $backendSettings)) {
        Write-Settings $backendSettings @(
            '# Written by start-local.ps1 of the SSO. Never commit this file.',
            'DB_HOST=localhost',
            "DB_PORT=$(Get-Setting $databaseSettings 'DB_HOST_PORT')",
            "DB_PASSWORD=$(Get-Setting $databaseSettings 'DB_PASSWORD')",
            'SSO_URL=http://localhost:9000',
            "SSO_CLIENT_SECRET=$clientSecret")
    }
    if ((Get-Setting $backendSettings 'SSO_CLIENT_SECRET') -ne $clientSecret) {
        Exit-With "SSO_CLIENT_SECRET in $backendSettings differs from RECEPTION_CLIENT_SECRET in $settings.`nThey have to be the same, otherwise nobody can sign in to the reception."
    }

    Invoke-Compose $Reception @('up', '-d', '--wait', 'db')

    $frontend = Join-Path $Reception 'frontend'
    if (-not (Test-Path (Join-Path $frontend 'node_modules'))) {
        Push-Location $frontend
        try { & npm ci } finally { Pop-Location }
        if ($LASTEXITCODE -ne 0) { Exit-With 'The packages of the reception pages could not be installed (see above).' }
    }
    Start-Process powershell.exe -WorkingDirectory $backend -ArgumentList '-NoExit', '-NoProfile', '-Command',
        "`$host.UI.RawUI.WindowTitle = 'Reception server (8090)'; mvn spring-boot:run"
    Start-Process powershell.exe -WorkingDirectory $frontend -ArgumentList '-NoExit', '-NoProfile', '-Command',
        "`$host.UI.RawUI.WindowTitle = 'Reception (5173)'; npm run dev -- --strictPort"
    Wait-Until 'http://localhost:8090/api/auth/csrf' 'the reception server' 240
    Wait-Until 'http://localhost:5173/' 'the reception' 60
}

# ---------------------------------------------------------------- done
Write-Step 'Ready'
Write-Host '  Single Sign-On and portal   http://localhost:9000'
if ($withReception) { Write-Host '  Reception                   http://localhost:5173' }
Write-Host "`n  First administrator         $(Get-Setting $settings 'SSO_ADMIN_USERNAME')"
Write-Host "  Password for the first time $(Get-Setting $settings 'SSO_ADMIN_PASSWORD')"
Write-Host '                              (a new one is chosen at the first sign-in; after that this one no longer works)'
