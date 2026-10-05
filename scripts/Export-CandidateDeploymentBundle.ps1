# Packages already built/scanned local candidates. Never builds, loads or starts services.
[CmdletBinding()]
param(
    [string]$AppImageArchive,
    [string]$AppScanReport,
    [string]$AppSourceArchive,
    [string]$AppSourceCommit
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Get-CandidateScanFacts {
    param([string]$ReportPath, [string]$ExpectedConfig)
    $report = Get-Content -LiteralPath $ReportPath -Raw | ConvertFrom-Json
    if ($report.source.target.imageID -cne $ExpectedConfig -or
        $report.descriptor.name -cne 'grype' -or $report.descriptor.version -cne '0.118.0' -or
        $report.descriptor.db.status.valid -ne $true) {
        throw 'Scan identity/tool/database mismatch.'
    }
    $policy = $report.descriptor.configuration
    if ($policy.'only-fixed' -ne $false -or $policy.'only-notfixed' -ne $false -or
        -not [string]::IsNullOrEmpty([string]$policy.'ignore-wontfix') -or $policy.'fail-on-severity' -cne 'high' -or
        $policy.platform -cne 'linux/amd64' -or @($policy.'vex-documents').Count -ne 0 -or
        @($policy.exclude).Count -ne 0) {
        throw 'Scan policy differs from the candidate high gate.'
    }
    # Grype adds its own exact-indirect-match defaults even with YAML ignore: [].
    if (@($policy.ignore | Where-Object { $_.'match-type' -cne 'exact-indirect-match' }).Count -ne 0) {
        throw 'Unexpected scan ignore rule.'
    }
    $critical = @($report.matches | Where-Object { $_.vulnerability.severity -eq 'Critical' }).Count
    $high = @($report.matches | Where-Object { $_.vulnerability.severity -eq 'High' }).Count
    if ($critical -ne 0 -or $high -ne 0) { throw 'Candidate scan fails the high gate.' }
    return [ordered]@{
        critical = $critical
        high = $high
        medium = @($report.matches | Where-Object { $_.vulnerability.severity -eq 'Medium' }).Count
        low = @($report.matches | Where-Object { $_.vulnerability.severity -eq 'Low' }).Count
        databaseBuilt = $report.descriptor.db.status.built
        databaseSchema = $report.descriptor.db.status.schemaVersion
        databaseValidAtScan = $report.descriptor.db.status.valid
        reportSha256 = (Get-FileHash -LiteralPath $ReportPath -Algorithm SHA256).Hash.ToLowerInvariant()
    }
}

function Assert-CandidateHash {
    param([string]$Path, [string]$Expected)
    if ($Expected -cnotmatch '^[a-f0-9]{64}$' -or
        (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant() -cne $Expected) {
        throw 'Candidate checksum mismatch.'
    }
}

function Assert-CandidateConfigMember {
    param([string]$Member)
    if ($Member -cnotmatch '^(blobs/sha256/[a-f0-9]{64}|[a-f0-9]{64}\.json)$') {
        throw 'Unsafe or unexpected image config member.'
    }
}

# Unit tests may dot-source the validation functions without creating a bundle.
if ($MyInvocation.InvocationName -eq '.') { return }
if (-not $AppImageArchive -or -not $AppScanReport -or -not $AppSourceArchive -or
    $AppSourceCommit -cnotmatch '^[a-f0-9]{40}$') {
    throw 'Supply -AppImageArchive, -AppScanReport, -AppSourceArchive and a full -AppSourceCommit.'
}
$repoRoot = Split-Path -Parent $PSScriptRoot
$evidenceRoot = [IO.Path]::GetFullPath((Join-Path $repoRoot 'build/stage14-evidence')) + [IO.Path]::DirectorySeparatorChar
foreach ($path in @($AppImageArchive, $AppScanReport, $AppSourceArchive)) {
    if (-not [IO.Path]::GetFullPath($path).StartsWith($evidenceRoot, [StringComparison]::OrdinalIgnoreCase) -or
        -not (Test-Path -LiteralPath $path -PathType Leaf)) {
        throw 'App inputs must be existing files inside build/stage14-evidence.'
    }
}
$resolvedCommit = (& git -C $repoRoot rev-parse ($AppSourceCommit + '^{commit}'))
if ($LASTEXITCODE -ne 0 -or $resolvedCommit.Trim() -cne $AppSourceCommit) { throw 'App source commit unavailable.' }
$tarPath = (Get-Command tar.exe -ErrorAction Stop).Source
$lockPath = Join-Path $repoRoot 'deploy/candidate-images.json'
$lock = Get-Content -LiteralPath $lockPath -Raw | ConvertFrom-Json
if ($lock.formatVersion -ne 1 -or $lock.platform -cne 'linux/amd64' -or
    $lock.status -cne 'LOCAL_CANDIDATES_NOT_DEPLOYMENT_ACCEPTED' -or $lock.images.Count -ne 4) {
    throw 'Unexpected candidate manifest.'
}
$services = @('nginx', 'postgres', 'redis', 'kafka')
$infra = @()
foreach ($row in $lock.images) {
    if ($row.service -notin $services) { throw 'Unknown or duplicate candidate service.' }
    $services = @($services | Where-Object { $_ -ne $row.service })
    $archive = [IO.Path]::GetFullPath((Join-Path $repoRoot $row.archive))
    $reportPath = [IO.Path]::GetFullPath((Join-Path $repoRoot $row.report))
    if (-not $archive.StartsWith($evidenceRoot, [StringComparison]::OrdinalIgnoreCase) -or
        -not $reportPath.StartsWith($evidenceRoot, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Infrastructure evidence is outside the expected directory.'
    }
    Assert-CandidateHash $archive $row.archiveSha256
    Assert-CandidateHash $reportPath $row.reportSha256
    $facts = Get-CandidateScanFacts $reportPath $row.configDigest
    $infra += [pscustomobject]@{ Row = $row; Archive = $archive; Report = $reportPath; Facts = $facts }
}

$bundleFiles = @('compose.deploy.yml', 'compose.deploy.candidate.yml', 'deploy/nginx.conf',
    'deploy/deployment.env.example', 'deploy/candidate-images.json', '.github/grype.yaml',
    'docs/EC2_DEPLOYMENT.md', 'docs/DEPLOYMENT_REPLACEMENT.md', 'docs/STAGE_14_STATUS.md',
    'docs/CANDIDATE_BUNDLE.md')
foreach ($relative in $bundleFiles) {
    if (-not (Test-Path -LiteralPath (Join-Path $repoRoot $relative) -PathType Leaf)) {
        throw "Missing deployment input: $relative"
    }
}
$outputRoot = Join-Path $repoRoot ('build/deployment/candidate-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' +
    [guid]::NewGuid().ToString('N').Substring(0, 8))
$payload = Join-Path $outputRoot 'payload'
$checks = Join-Path $outputRoot 'checks'
$null = New-Item -ItemType Directory -Path $outputRoot
$null = New-Item -ItemType Directory -Path $payload, $checks

# Regenerate the exact clean source archive; a revision label alone is insufficient.
$sourceCheck = Join-Path $checks 'app-source.tar'
$sourceInputs = @('Dockerfile', '.dockerignore', 'gradlew', 'gradle/wrapper',
    'build.gradle', 'settings.gradle', 'gradle.properties', 'src/main')
& git -C $repoRoot archive --format=tar --output $sourceCheck $AppSourceCommit -- @sourceInputs
if ($LASTEXITCODE -ne 0) { throw 'Cannot regenerate app commit inputs.' }
$sourceHash = (Get-FileHash -LiteralPath $sourceCheck -Algorithm SHA256).Hash.ToLowerInvariant()
Assert-CandidateHash $AppSourceArchive $sourceHash

$appReference = 'realtime-transfer-fds:sha-' + $AppSourceCommit
$manifestRaw = & $tarPath -xOf $AppImageArchive manifest.json
if ($LASTEXITCODE -ne 0) { throw 'Cannot read app archive manifest.' }
$imageManifest = @($manifestRaw | ConvertFrom-Json)
if ($imageManifest.Count -ne 1 -or $imageManifest[0].RepoTags -notcontains $appReference) {
    throw 'App archive tag/manifest mismatch.'
}
$member = $imageManifest[0].Config
Assert-CandidateConfigMember $member
& $tarPath -xf $AppImageArchive -C $checks $member
if ($LASTEXITCODE -ne 0) { throw 'Cannot read app config.' }
$configPath = Join-Path $checks $member
if ((Get-Item -LiteralPath $configPath).Attributes -band [IO.FileAttributes]::ReparsePoint) {
    throw 'Refusing a linked config file.'
}
$configId = 'sha256:' + (Get-FileHash -LiteralPath $configPath -Algorithm SHA256).Hash.ToLowerInvariant()
$appConfig = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
if ($appConfig.os -cne 'linux' -or $appConfig.architecture -cne 'amd64' -or
    $appConfig.config.User -cne '10001:10001' -or
    $appConfig.config.Labels.'org.opencontainers.image.revision' -cne $AppSourceCommit) {
    throw 'App config platform/user/revision mismatch.'
}
$appFacts = Get-CandidateScanFacts $AppScanReport $configId
$bundleImages = @([ordered]@{
    service = 'app'; reference = $appReference; configDigest = $configId
    sourceCommit = $AppSourceCommit; sourceArchiveSha256 = $sourceHash
    archive = 'images/app.tar'; scanReport = 'reports/app.json'; scan = $appFacts
})
$copyInputs = @()
foreach ($relative in $bundleFiles) {
    $copyInputs += [pscustomobject]@{ Source = (Join-Path $repoRoot $relative); Target = $relative }
}
$copyInputs += [pscustomobject]@{ Source = $AppImageArchive; Target = 'images/app.tar' }
$copyInputs += [pscustomobject]@{ Source = $AppScanReport; Target = 'reports/app.json' }
$copyInputs += [pscustomobject]@{ Source = $AppSourceArchive; Target = 'sources/app-build-inputs.tar' }
foreach ($item in $infra) {
    $row = $item.Row
    $copyInputs += [pscustomobject]@{ Source = $item.Archive; Target = "images/$($row.service).tar" }
    $copyInputs += [pscustomobject]@{ Source = $item.Report; Target = "reports/$($row.service).json" }
    $bundleImages += [ordered]@{
        service = $row.service; reference = $row.reference; configDigest = $row.configDigest
        desktopImageIndexId = $row.desktopImageId; archive = "images/$($row.service).tar"
        scanReport = "reports/$($row.service).json"; scan = $item.Facts
        sourceProvenance = 'Previously built candidate recipe; source commit linkage requires a separate verified source receipt. Not signed build provenance.'
    }
}
$checksums = @()
foreach ($copyEntry in $copyInputs) {
    $destination = Join-Path $payload $copyEntry.Target
    $null = New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force
    Copy-Item -LiteralPath $copyEntry.Source -Destination $destination
    $sourceFileHash = (Get-FileHash -LiteralPath $copyEntry.Source -Algorithm SHA256).Hash.ToLowerInvariant()
    Assert-CandidateHash $destination $sourceFileHash
    $checksums += "$sourceFileHash  $($copyEntry.Target)"
}
$utf8 = [Text.UTF8Encoding]::new($false)
$bundleManifest = [ordered]@{
    formatVersion = 2; exportedAtUtc = [DateTime]::UtcNow.ToString('o'); platform = 'linux/amd64'
    status = 'TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED'
    appSourceCommit = $AppSourceCommit
    deploymentSourceState = 'NOT_LINKED_BY_THIS_EXPORTER; exact files covered by SHA256SUMS; verify a separate deployment source receipt'
    securityEvidence = 'Reported gate results at recorded DB dates, not a new infrastructure scan or service compatibility acceptance.'
    requiresBeforeReplacement = @('Patch/license maintenance acceptance', 'Final deployment source commit linkage',
        'Native Linux import identity verification', 'Consistent DB/Redis/Kafka backup and isolated restore',
        'Stage-end compatibility/rollback/full regression and EC2 acceptance')
    images = $bundleImages
}
[IO.File]::WriteAllText((Join-Path $payload 'bundle-manifest.json'), ($bundleManifest | ConvertTo-Json -Depth 12) + "`n", $utf8)
$manifestHash = (Get-FileHash -LiteralPath (Join-Path $payload 'bundle-manifest.json')).Hash.ToLowerInvariant()
$checksums += "$manifestHash  bundle-manifest.json"
[IO.File]::WriteAllText((Join-Path $payload 'SHA256SUMS'), ($checksums -join "`n") + "`n", $utf8)
$archivePath = Join-Path $outputRoot 'fds-candidate-deployment.tar.gz'
$members = @($copyInputs | ForEach-Object { $_.Target }) + @('bundle-manifest.json', 'SHA256SUMS')
& $tarPath -czf $archivePath -C $payload @members
if ($LASTEXITCODE -ne 0) { throw 'Bundle compression failed; partial output retained, not accepted.' }
$archiveHash = (Get-FileHash -LiteralPath $archivePath).Hash.ToLowerInvariant()
[IO.File]::WriteAllText(($archivePath + '.sha256'), "$archiveHash  fds-candidate-deployment.tar.gz`n", $utf8)
[pscustomobject]@{
    Archive = $archivePath; SHA256 = $archiveHash; SizeMiB = [math]::Round((Get-Item $archivePath).Length / 1MB, 1)
    AppReference = $appReference; AppConfigDigest = $configId; ImageCount = $bundleImages.Count
    Status = $bundleManifest.status
}
