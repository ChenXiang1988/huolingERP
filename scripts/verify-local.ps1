<#
.SYNOPSIS
  Huoling ERP local smoke verification: disposable PostgreSQL 16 + Redis 7 +
  spring-boot:run + login/core endpoints + frontend build.

.DESCRIPTION
  Uses disposable Docker containers only; never connects to an existing database.
  On both success and failure it stops the backend started by this run, removes
  containers created by this run, and clears temporary environment variables.
  On failure it keeps the log directory and prints its path.

  ASCII-only on purpose: this script must parse in Windows PowerShell 5.1,
  which treats UTF-8 files without a BOM as the system ANSI code page.

.EXAMPLE
  ./scripts/verify-local.ps1
  ./scripts/verify-local.ps1 -SkipWebBuild
  ./scripts/verify-local.ps1 -UseMemoryCache
#>
param(
    [string]$JavaHome,
    [int]$ServerPort = 18080,
    [int]$PgPort = 15432,
    [int]$RedisPort = 16379,
    [switch]$UseMemoryCache,
    [switch]$SkipWebBuild
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$mvnw = Join-Path $root 'mvnw.cmd'

function Write-Step([string]$Message) {
    Write-Host "[verify] $Message" -ForegroundColor Cyan
}

function Invoke-Native {
    # Windows PowerShell 5.1 turns redirected native stderr into error records;
    # run native tools with Continue locally and check ExitCode explicitly.
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [string[]]$Arguments = @()
    )
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        if ($Arguments.Count -gt 0) {
            $raw = & $FilePath @Arguments 2>&1
        } else {
            $raw = & $FilePath 2>&1
        }
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    return New-Object psobject -Property @{
        Output = ($raw | Out-String).Trim()
        ExitCode = $code
    }
}

function Resolve-Jdk21 {
    param([string]$Requested)

    $candidates = @()
    if ($Requested) { $candidates += $Requested }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    $userJava = Join-Path $env:USERPROFILE 'java'
    if (Test-Path -LiteralPath $userJava) {
        $candidates += Get-ChildItem -LiteralPath $userJava -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
            ForEach-Object { $_.FullName }
    }
    foreach ($dir in ($candidates | Where-Object { $_ } | Select-Object -Unique)) {
        $java = Join-Path $dir 'bin\java.exe'
        if (-not (Test-Path -LiteralPath $java)) { continue }
        $versionResult = Invoke-Native -FilePath $java -Arguments @('-version')
        if ($versionResult.Output -match 'version "21\.') { return $dir }
    }
    throw 'JDK 21 was not found. Set JAVA_HOME to a JDK 21 installation or pass -JavaHome.'
}

function Test-PortAvailable([int]$Port) {
    $listener = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    return -not $listener
}

$runId = 'huoling-verify-' + (Get-Date -Format 'MMddHHmmss') + '-' + $PID
$pgName = "$runId-pg"
$redisName = "$runId-redis"
$logDir = Join-Path ([IO.Path]::GetTempPath()) $runId
$backendOut = Join-Path $logDir 'backend.out.log'
$backendErr = Join-Path $logDir 'backend.err.log'
$webLog = Join-Path $logDir 'web-build.log'
$webErr = Join-Path $logDir 'web-build.err.log'
$backendProc = $null
$createdPg = $false
$createdRedis = $false
$succeeded = $false
$exitCode = 0
$baseUrl = "http://127.0.0.1:$ServerPort/api"

New-Item -ItemType Directory -Force -Path $logDir | Out-Null

try {
    if (-not (Test-Path -LiteralPath $mvnw)) { throw "Maven Wrapper not found: $mvnw" }
    $resolvedJava = Resolve-Jdk21 -Requested $JavaHome
    $env:JAVA_HOME = $resolvedJava
    Write-Step "JDK 21: $resolvedJava"

    foreach ($port in @($ServerPort, $PgPort, $RedisPort)) {
        if (-not (Test-PortAvailable $port)) {
            throw "Port $port is already in use. Free it or pass -ServerPort / -PgPort / -RedisPort."
        }
    }

    $dockerInfo = Invoke-Native -FilePath 'docker' -Arguments @('info', '--format', '{{.ServerVersion}}')
    $dockerVersion = $dockerInfo.Output
    if ($dockerInfo.ExitCode -ne 0 -or -not $dockerVersion) {
        throw "Docker engine is not available. Start Docker Desktop first. $dockerVersion"
    }
    Write-Step "Docker engine: $dockerVersion"

    $pgPass = [guid]::NewGuid().ToString('N') + 'Aa1'
    $redisPass = if ($UseMemoryCache) { $null } else { [guid]::NewGuid().ToString('N') + 'Aa1' }
    $sqlPath = (Join-Path $root 'sql\init.sql') -replace '\\', '/'

    Write-Step "Starting disposable PostgreSQL 16 on 127.0.0.1:$PgPort ..."
    $createdPg = $true
    $pgArgs = @(
        'run', '-d', '--rm', '--name', $pgName, '--label', 'huoling.verify=1',
        '-e', 'POSTGRES_USER=huoling',
        '-e', 'POSTGRES_DB=huoling_erp',
        '-e', "POSTGRES_PASSWORD=$pgPass",
        '-e', 'TZ=Asia/Shanghai',
        '-p', "127.0.0.1:${PgPort}:5432",
        '-v', "${sqlPath}:/docker-entrypoint-initdb.d/01-init.sql:ro",
        'postgres:16'
    )
    $pgRun = Invoke-Native -FilePath 'docker' -Arguments $pgArgs
    if ($pgRun.ExitCode -ne 0) { throw "PostgreSQL container failed to start: $($pgRun.Output)" }

    Write-Step 'Waiting for sql/init.sql to finish (checking the admin seed user) ...'
    $pgReady = $false
    for ($i = 0; $i -lt 120; $i++) {
        Start-Sleep -Seconds 2
        $status = (Invoke-Native -FilePath 'docker' -Arguments @('inspect', '-f', '{{.State.Status}}', $pgName)).Output
        if ($status -eq 'exited' -or $status -eq 'dead') {
            $logs = (Invoke-Native -FilePath 'docker' -Arguments @('logs', '--tail', '40', $pgName)).Output
            throw "PostgreSQL container exited early. $logs"
        }
        # Check over TCP as the application will connect. The official image
        # serves init.sql from a temporary socket-only server first, so a
        # successful local-socket query is not enough to start the backend.
        $adminQuery = Invoke-Native -FilePath 'docker' -Arguments @('exec', '-e', "PGPASSWORD=$pgPass", $pgName, 'psql', '-h', '127.0.0.1', '-U', 'huoling', '-d', 'huoling_erp', '-tAc', "SELECT count(*) FROM sys_user WHERE username='admin';")
        if ($adminQuery.ExitCode -eq 0 -and $adminQuery.Output -eq '1') {
            $pgReady = $true
            break
        }
    }
    if (-not $pgReady) { throw 'Timed out waiting 240 seconds for PostgreSQL initialization. Check docker logs.' }
    Write-Step 'PostgreSQL initialization complete'

    if (-not $UseMemoryCache) {
        Write-Step "Starting disposable Redis 7 on 127.0.0.1:$RedisPort ..."
        $createdRedis = $true
        $redisArgs = @(
            'run', '-d', '--rm', '--name', $redisName, '--label', 'huoling.verify=1',
            '-p', "127.0.0.1:${RedisPort}:6379", 'redis:7-alpine',
            'redis-server', '--requirepass', $redisPass, '--appendonly', 'no'
        )
        $redisRun = Invoke-Native -FilePath 'docker' -Arguments $redisArgs
        if ($redisRun.ExitCode -ne 0) { throw "Redis container failed to start: $($redisRun.Output)" }
        $redisReady = $false
        for ($i = 0; $i -lt 30; $i++) {
            Start-Sleep -Seconds 1
            $ping = Invoke-Native -FilePath 'docker' -Arguments @('exec', '-e', "REDISCLI_AUTH=$redisPass", $redisName, 'redis-cli', 'ping')
            if ($ping.Output -eq 'PONG') {
                $redisReady = $true
                break
            }
        }
        if (-not $redisReady) { throw 'Redis was not ready within 30 seconds.' }
        Write-Step 'Redis ready'
    }

    $env:DB_URL = "jdbc:postgresql://127.0.0.1:${PgPort}/huoling_erp"
    $env:DB_USERNAME = 'huoling'
    $env:DB_PASSWORD = $pgPass
    $env:SERVER_PORT = "$ServerPort"
    $env:HUOLING_ECOM_DEMO_DATA = 'false'
    if ($UseMemoryCache) {
        $env:HUOLING_CACHE_TYPE = 'memory'
        Remove-Item Env:REDIS_HOST, Env:REDIS_PORT, Env:REDIS_PASSWORD -ErrorAction SilentlyContinue
    } else {
        $env:HUOLING_CACHE_TYPE = 'redis'
        $env:REDIS_HOST = '127.0.0.1'
        $env:REDIS_PORT = "$RedisPort"
        $env:REDIS_PASSWORD = $redisPass
    }

    $cacheMode = if ($UseMemoryCache) { 'memory' } else { 'redis' }
    Write-Step "Starting backend spring-boot:run (port $ServerPort, cache $cacheMode) ..."
    $backendProc = Start-Process -FilePath $env:ComSpec `
        -ArgumentList '/d /c mvnw.cmd -B -pl huoling-admin -am test-compile spring-boot:run' `
        -WorkingDirectory $root -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput $backendOut -RedirectStandardError $backendErr

    $ready = $false
    $deadline = (Get-Date).AddSeconds(180)
    while ((Get-Date) -lt $deadline) {
        if ($backendProc.HasExited) { break }
        try {
            $resp = Invoke-WebRequest -Uri "$baseUrl/auth/config" -TimeoutSec 3 -UseBasicParsing -ErrorAction Stop
            if ($resp.StatusCode -eq 200) {
                $cfg = $resp.Content | ConvertFrom-Json
                if ($cfg.code -eq 200) {
                    $ready = $true
                    break
                }
            }
        } catch {
            # Service is not up yet; keep waiting.
        }
        Start-Sleep -Milliseconds 800
    }

    if (-not $ready) {
        $tail = ''
        foreach ($f in @($backendOut, $backendErr)) {
            if (Test-Path -LiteralPath $f) {
                $tail += "`n--- $([IO.Path]::GetFileName($f)) ---`n" + ((Get-Content -LiteralPath $f -Tail 40) -join "`n")
            }
        }
        throw "Backend was not ready within 180 seconds. Log directory: $logDir`n$tail"
    }
    Write-Step "Backend is up: $baseUrl"

    $loginBody = '{"username":"admin","password":"admin123"}'
    $loginResp = Invoke-WebRequest -Uri "$baseUrl/auth/login" -Method Post `
        -Body ([Text.Encoding]::UTF8.GetBytes($loginBody)) `
        -ContentType 'application/json; charset=utf-8' -TimeoutSec 20 -UseBasicParsing -ErrorAction Stop
    $login = $loginResp.Content | ConvertFrom-Json
    if ($login.code -ne 200 -or -not $login.data.token) { throw "Admin login failed: $($login.msg)" }
    $headers = @{ Authorization = "Bearer $($login.data.token)" }

    $info = (Invoke-WebRequest -Uri "$baseUrl/auth/info" -Headers $headers -TimeoutSec 20 -UseBasicParsing -ErrorAction Stop).Content | ConvertFrom-Json
    if ($info.code -ne 200) { throw "GET /auth/info failed: $($info.msg)" }
    $menus = (Invoke-WebRequest -Uri "$baseUrl/auth/menus" -Headers $headers -TimeoutSec 20 -UseBasicParsing -ErrorAction Stop).Content | ConvertFrom-Json
    if ($menus.code -ne 200) { throw "GET /auth/menus failed: $($menus.msg)" }
    $menuCount = @($menus.data).Count
    if ($menuCount -lt 1) { throw 'GET /auth/menus returned no menus' }
    Write-Step "Admin login, user info and menu endpoints passed (top-level menus: $menuCount)"

    if (-not $SkipWebBuild) {
        Write-Step 'Building frontend huoling-web ...'
        $webProc = Start-Process -FilePath $env:ComSpec -ArgumentList '/d /c npm run build' `
            -WorkingDirectory (Join-Path $root 'huoling-web') -PassThru -Wait -WindowStyle Hidden `
            -RedirectStandardOutput $webLog -RedirectStandardError $webErr
        if ($webProc.ExitCode -ne 0) {
            $tail = ''
            foreach ($f in @($webLog, $webErr)) {
                if (Test-Path -LiteralPath $f) { $tail += "`n--- $([IO.Path]::GetFileName($f)) ---`n" + ((Get-Content -LiteralPath $f -Tail 30) -join "`n") }
            }
            throw "Frontend build failed. Log directory: $logDir$tail"
        }
        Write-Step 'Frontend build passed'
    } else {
        Write-Step 'Frontend build skipped (-SkipWebBuild)'
    }

    $succeeded = $true
    Write-Host '[verify] ALL CHECKS PASSED' -ForegroundColor Green
} catch {
    $exitCode = 1
    Write-Host "[verify] FAILED: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    Write-Step 'Cleaning up verification environment ...'

    if ($backendProc) {
        try {
            $listeners = Get-NetTCPConnection -LocalPort $ServerPort -State Listen -ErrorAction SilentlyContinue
            foreach ($listener in $listeners) {
                Stop-Process -Id $listener.OwningProcess -Force -ErrorAction SilentlyContinue
            }
            Start-Sleep -Milliseconds 600
            # Kill the whole process tree started by cmd /c mvnw.cmd
            # (cmd -> Maven JVM -> forked Spring Boot JVM).
            $null = Invoke-Native -FilePath 'taskkill.exe' -Arguments @('/PID', "$($backendProc.Id)", '/T', '/F')
        } catch { }
    }

    if ($createdPg) { $null = Invoke-Native -FilePath 'docker' -Arguments @('rm', '-f', $pgName) }
    if ($createdRedis) { $null = Invoke-Native -FilePath 'docker' -Arguments @('rm', '-f', $redisName) }

    foreach ($var in @('DB_URL','DB_USERNAME','DB_PASSWORD','SERVER_PORT','HUOLING_CACHE_TYPE','REDIS_HOST','REDIS_PORT','REDIS_PASSWORD','HUOLING_ECOM_DEMO_DATA')) {
        Remove-Item "Env:$var" -ErrorAction SilentlyContinue
    }

    if ($succeeded) {
        Remove-Item -LiteralPath $logDir -Recurse -Force -ErrorAction SilentlyContinue
        Write-Step 'Verification environment cleaned up'
    } else {
        Write-Host "[verify] Logs kept at: $logDir" -ForegroundColor Yellow
    }
}

exit $exitCode
