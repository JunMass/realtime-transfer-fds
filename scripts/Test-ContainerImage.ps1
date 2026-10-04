param(
    [string]$DockerPath = 'docker',
    [ValidateRange(1024, 65535)][int]$Port = 18080
)

# Explicit stage-end opt-in. Owns only the fresh fds-image-smoke project.
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$compose = @('compose', '--env-file', (Join-Path $repo 'compose.image-smoke.env'),
    '-p', 'fds-image-smoke', '-f', (Join-Path $repo 'compose.image-smoke.yml'))
$keys = @('IMAGE_SMOKE_DB_PASSWORD', 'IMAGE_SMOKE_READER_HASH', 'IMAGE_SMOKE_OPERATOR_HASH',
    'IMAGE_SMOKE_HTTP_PORT', 'IMAGE_SMOKE_APP_IMAGE')
$saved = @{}
$owned = $false
$results = [ordered]@{ startedAt = [DateTime]::UtcNow.ToString('o'); status = 'FAIL' }

function Invoke-DockerChecked {
    param([string[]]$Arguments)
    $output = & $DockerPath @Arguments
    if ($LASTEXITCODE -ne 0) { throw 'Docker command failed; inspect the stage-end logs.' }
    return $output
}

function New-SmokeCredential {
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $bytes = New-Object byte[] 32
        $rng.GetBytes($bytes)
        $token = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
        $hash = [BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($token))).Replace('-', '').ToLowerInvariant()
        return @{ Token = $token; Hash = $hash }
    } finally { $rng.Dispose(); $sha.Dispose() }
}

function Assert-Http {
    param([string]$Path, [int]$Expected, [string]$Token = '', [string]$Method = 'GET', [string]$Body = '')
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $request = @{ Uri = "http://127.0.0.1:$Port$Path"; Method = $Method; Headers = $headers; TimeoutSec = 5; UseBasicParsing = $true }
    if ($Body) { $request.Body = $Body; $request.ContentType = 'application/json' }
    $content = $null
    try {
        $response = Invoke-WebRequest @request
        $status = [int]$response.StatusCode
        $content = if ($response.Content -is [byte[]]) {
            [Text.Encoding]::UTF8.GetString($response.Content)
        } else { [string]$response.Content }
    } catch {
        if (-not $_.Exception.Response) { throw 'HTTP connection failed.' }
        $status = [int]$_.Exception.Response.StatusCode
    }
    if ($status -ne $Expected) { throw "Unexpected HTTP status for $Method $Path : $status (expected $Expected)" }
    Write-Host "PASS HTTP $Method $Path $status"
    return $content
}

foreach ($key in $keys) { $saved[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }
try {
    $existing = @(Invoke-DockerChecked @('ps', '-aq', '--filter', 'label=com.docker.compose.project=fds-image-smoke'))
    $volumes = @(Invoke-DockerChecked @('volume', 'ls', '-q', '--filter', 'label=com.docker.compose.project=fds-image-smoke'))
    $networks = @(Invoke-DockerChecked @('network', 'ls', '-q', '--filter', 'label=com.docker.compose.project=fds-image-smoke'))
    if ($existing.Count -or $volumes.Count -or $networks.Count) { throw 'Existing smoke resources found; refusing to reuse or remove them.' }
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $Port)
    try { $listener.Start() } finally { $listener.Stop() }
    $beforeIds = @(Invoke-DockerChecked @('ps', '-q', '--filter', 'label=com.docker.compose.project=realtime-transfer-fds'))
    $reader = New-SmokeCredential
    $operator = New-SmokeCredential
    $db = New-SmokeCredential
    $env:IMAGE_SMOKE_READER_HASH = $reader.Hash
    $env:IMAGE_SMOKE_OPERATOR_HASH = $operator.Hash
    $env:IMAGE_SMOKE_DB_PASSWORD = $db.Token
    $env:IMAGE_SMOKE_HTTP_PORT = [string]$Port
    $env:IMAGE_SMOKE_APP_IMAGE = 'realtime-transfer-fds:local-dirty'
    $results.imageId = (Invoke-DockerChecked @('image', 'inspect', $env:IMAGE_SMOKE_APP_IMAGE, '--format', '{{.Id}}')) -join ''
    $null = Invoke-DockerChecked ($compose + @('config', '--quiet'))
    $owned = $true
    Invoke-DockerChecked ($compose + @('up', '-d', '--wait', '--wait-timeout', '180')) | Out-Host
    $ready = $false
    $deadline = [DateTime]::UtcNow.AddSeconds(60)
    while ([DateTime]::UtcNow -lt $deadline) {
        try {
            $health = Invoke-RestMethod "http://127.0.0.1:$Port/actuator/health" -TimeoutSec 3
            if ($health.status -eq 'UP') { $ready = $true; break }
        } catch { }
        Start-Sleep -Seconds 1
    }
    if (-not $ready) { throw 'App did not become healthy within 60 seconds.' }
    $null = Assert-Http '/actuator/health/liveness' 200
    $readiness = Assert-Http '/actuator/health/readiness' 200 $reader.Token | ConvertFrom-Json
    if ($readiness.status -ne 'UP') { throw 'Readiness is not UP.' }
    $null = Assert-Http '/api/accounts/1' 401
    $null = Assert-Http '/api/accounts/1' 404 $reader.Token
    $null = Assert-Http '/api/accounts' 403 $reader.Token 'POST' '{}'
    $null = Assert-Http '/api/accounts' 400 $operator.Token 'POST' '{}'
    $account = Assert-Http '/api/accounts' 201 $operator.Token 'POST' '{"accountNumber":"image-smoke-001","initialBalance":1000}' | ConvertFrom-Json
    $stored = Assert-Http "/api/accounts/$($account.id)" 200 $reader.Token | ConvertFrom-Json
    if ($stored.balance -ne 1000 -or $stored.accountNumber -ne 'image-smoke-001') { throw 'Stored synthetic account differs.' }
    $appId = (Invoke-DockerChecked ($compose + @('ps', '-q', 'app'))) -join ''
    $hardening = Invoke-DockerChecked @('inspect', $appId, '--format', '{{.Config.User}} {{.HostConfig.ReadonlyRootfs}}')
    if (($hardening -join '') -ne '10001:10001 true') { throw 'Runtime hardening mismatch.' }
    $null = Invoke-DockerChecked ($compose + @('exec', '-T', 'app', 'sh', '-ec',
        'test "$(id -u)" = 10001; test ! -w /app/app.jar; test -w /tmp; test ! -e /workspace; test ! -e /app/.env; test ! -e /app/gradlew; test -z "$(command -v javac)"'))
    $migrations = (Invoke-DockerChecked ($compose + @('exec', '-T', 'postgres', 'psql', '-U', 'image_smoke', '-d', 'image_smoke', '-Atc',
        'select count(*) from flyway_schema_history where success and version is not null;'))) -join ''
    if ($migrations.Trim() -ne '6') { throw 'Expected Flyway V1 through V6.' }
    $null = Invoke-DockerChecked ($compose + @('stop', 'app'))
    $exitState = (Invoke-DockerChecked @('inspect', $appId, '--format', '{{.State.ExitCode}} {{.State.OOMKilled}}')) -join ''
    if ($exitState -ne '143 false' -and $exitState -ne '0 false') { throw "Unexpected shutdown state: $exitState" }
    $shutdownLog = (Invoke-DockerChecked ($compose + @('logs', '--no-color', 'app'))) -join "`n"
    if ($shutdownLog -notmatch 'Shutdown completed') { throw 'Missing datasource shutdown confirmation.' }
    foreach ($id in $beforeIds) {
        if (((Invoke-DockerChecked @('inspect', $id, '--format', '{{.State.Running}}')) -join '') -ne 'true') { throw 'A pre-existing container is no longer running.' }
    }
    $results.httpChecks = 8
    $results.flywayMigrations = 6
    $results.nonRootReadOnly = $true
    $results.shutdownState = $exitState
    $results.preExistingContainersRunning = $true
    $results.status = 'PASS'
    Write-Host 'PASS: image HTTP/auth/DB, runtime hardening, migrations, SIGTERM, existing containers'
} finally {
    try {
        if ($owned) {
            # No pre-existing project resources passed preflight; remove only this run's data.
            Invoke-DockerChecked ($compose + @('down', '--volumes', '--timeout', '30')) | Out-Host
            $results.cleaned = $true
            Write-Host 'Removed only disposable fds-image-smoke resources and synthetic data.'
        }
    } finally {
        foreach ($key in $keys) { [Environment]::SetEnvironmentVariable($key, $saved[$key], 'Process') }
        $results.finishedAt = [DateTime]::UtcNow.ToString('o')
        $evidence = Join-Path $repo 'build/stage13-evidence'
        $null = New-Item -ItemType Directory -Path $evidence -Force
        $results | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $evidence 'image-smoke.json') -Encoding UTF8
    }
}
