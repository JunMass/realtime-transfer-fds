# Exports the already accepted stage-13 local image, without building or starting it.
[CmdletBinding()]
param([string]$DockerPath)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$image = 'realtime-transfer-fds:local-dirty'
$expectedLocalId = 'sha256:64e6b87d5c418e21202472038eda9d483be0aa89689c26405723742b489f7804'
$expectedConfigId = 'sha256:0a37489beadaa777095b4da6c99763acce1f639935ef14a279ff7ef9b81cb97e'

if (-not $DockerPath) {
    $dockerCommand = Get-Command docker -ErrorAction SilentlyContinue
    if ($dockerCommand) {
        $DockerPath = $dockerCommand.Source
    } else {
        $DockerPath = Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin/docker.exe'
    }
}
if (-not (Test-Path -LiteralPath $DockerPath -PathType Leaf)) {
    throw 'Docker executable not found; specify -DockerPath.'
}
$tarPath = (Get-Command tar.exe -ErrorAction Stop).Source
$metadataJson = & $DockerPath image inspect $image --format '{{json .}}'
if ($LASTEXITCODE -ne 0) { throw 'Accepted local image is unavailable.' }
$metadata = $metadataJson | ConvertFrom-Json
if ($metadata.Id -ne $expectedLocalId -or $metadata.Os -ne 'linux' -or
    $metadata.Architecture -ne 'amd64' -or $metadata.Config.User -ne '10001:10001' -or
    $metadata.Config.Labels.'org.opencontainers.image.revision' -ne 'local-dirty') {
    throw 'Image identity/platform/revision differs from the accepted local baseline.'
}
$reportPath = Join-Path $repoRoot 'build/stage13-evidence/grype-linux-patched.json'
$report = Get-Content -LiteralPath $reportPath -Raw | ConvertFrom-Json
if ($report.source.target.imageID -ne $expectedConfigId -or
    @($report.matches | Where-Object { $_.vulnerability.severity -in @('High', 'Critical') }).Count -ne 0) {
    throw 'Cached stage-13 report does not match the accepted image/gate.'
}

$bundleFiles = @('compose.deploy.yml', 'deploy/nginx.conf',
    'deploy/deployment.env.example', 'docs/EC2_DEPLOYMENT.md')
foreach ($relative in $bundleFiles) {
    if (-not (Test-Path -LiteralPath (Join-Path $repoRoot $relative) -PathType Leaf)) {
        throw "Missing deployment input: $relative"
    }
}
$outputRoot = Join-Path $repoRoot ('build/deployment/' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' +
    [guid]::NewGuid().ToString('N').Substring(0, 8))
$payloadRoot = Join-Path $outputRoot 'payload'
$null = New-Item -ItemType Directory -Path $payloadRoot -Force
foreach ($relative in $bundleFiles) {
    $destination = Join-Path $payloadRoot $relative
    $null = New-Item -ItemType Directory -Path (Split-Path $destination -Parent) -Force
    Copy-Item -LiteralPath (Join-Path $repoRoot $relative) -Destination $destination
}
$imageArchive = Join-Path $payloadRoot 'app-image.tar'
& $DockerPath image save --platform linux/amd64 --output $imageArchive $image
if ($LASTEXITCODE -ne 0) { throw 'Image export failed; incomplete output is retained for inspection.' }

# Docker Desktop's image index ID can differ from the Linux engine's config ID.
$manifestJson = & $tarPath -xOf $imageArchive manifest.json
if ($LASTEXITCODE -ne 0) { throw 'Cannot read exported image manifest.' }
$manifest = @($manifestJson | ConvertFrom-Json)
if ($manifest.Count -ne 1 -or $manifest[0].RepoTags -notcontains $image) {
    throw 'Unexpected exported image manifest/tags.'
}
$configMember = $manifest[0].Config
if ($configMember -notmatch '^(blobs/sha256/[a-f0-9]{64}|[a-f0-9]{64}\.json)$') {
    throw 'Unexpected config member path; refusing extraction.'
}
$configRoot = Join-Path $outputRoot 'config-check'
$null = New-Item -ItemType Directory -Path $configRoot
& $tarPath -xf $imageArchive -C $configRoot $configMember
if ($LASTEXITCODE -ne 0) { throw 'Cannot extract image config.' }
$configPath = Join-Path $configRoot $configMember
$configId = 'sha256:' + (Get-FileHash -LiteralPath $configPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($configId -ne $expectedConfigId) { throw 'Exported config digest does not match stage-13 evidence.' }

$utf8 = [System.Text.UTF8Encoding]::new($false)
$bundleManifest = [ordered]@{
    formatVersion = 1
    exportedAtUtc = [DateTime]::UtcNow.ToString('o')
    imageTag = $image
    platform = 'linux/amd64'
    localImageIndexId = $metadata.Id
    imageConfigId = $configId
    revision = 'local-dirty'
    provenance = 'Stage-13 accepted local artifact; NOT the clean GitHub CI image.'
    cachedScanReportSha256 = (Get-FileHash -LiteralPath $reportPath).Hash.ToLowerInvariant()
    securityEvidence = 'Historical stage-13 Linux report: Critical 0/High 0; not a new stage-14 scan.'
}
[System.IO.File]::WriteAllText((Join-Path $payloadRoot 'bundle-manifest.json'),
    ($bundleManifest | ConvertTo-Json) + "`n", $utf8)
$checksumFiles = @($bundleFiles) + @('app-image.tar', 'bundle-manifest.json')
$checksums = foreach ($relative in $checksumFiles) {
    (Get-FileHash -LiteralPath (Join-Path $payloadRoot $relative)).Hash.ToLowerInvariant() + '  ' + $relative
}
[System.IO.File]::WriteAllText((Join-Path $payloadRoot 'SHA256SUMS'), ($checksums -join "`n") + "`n", $utf8)
$archivePath = Join-Path $outputRoot 'fds-deployment.tar.gz'
& $tarPath -czf $archivePath -C $payloadRoot @checksumFiles SHA256SUMS
if ($LASTEXITCODE -ne 0) { throw 'Deployment bundle compression failed.' }
$archiveHash = (Get-FileHash -LiteralPath $archivePath).Hash.ToLowerInvariant()
[System.IO.File]::WriteAllText((Join-Path $outputRoot 'fds-deployment.tar.gz.sha256'),
    "$archiveHash  fds-deployment.tar.gz`n", $utf8)
[pscustomobject]@{
    Archive = $archivePath
    SizeMiB = [math]::Round((Get-Item -LiteralPath $archivePath).Length / 1MB, 1)
    SHA256 = $archiveHash
    ImageTag = $image
    ImageConfigId = $configId
}
