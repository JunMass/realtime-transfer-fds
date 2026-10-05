param([string]$DockerPath)

# Read-only Desktop preflight; not a deployment or a current vulnerability scan.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$repoRoot = Split-Path -Parent $PSScriptRoot
if (-not $DockerPath) {
    $dockerCommand = Get-Command docker -ErrorAction SilentlyContinue
    if ($dockerCommand) { $DockerPath = $dockerCommand.Source }
    else {
        $DockerPath = Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'
    }
}
if (-not (Test-Path -LiteralPath $DockerPath -PathType Leaf)) {
    throw 'Docker executable not found. Supply -DockerPath.'
}
$manifest = Get-Content -Raw -LiteralPath (Join-Path $repoRoot 'deploy/candidate-images.json') | ConvertFrom-Json
if ($manifest.formatVersion -ne 1 -or $manifest.platform -ne 'linux/amd64' -or
    $manifest.status -ne 'LOCAL_CANDIDATES_NOT_DEPLOYMENT_ACCEPTED' -or
    $manifest.images.Count -ne 4) {
    throw 'Unexpected candidate manifest.'
}
$services = @('nginx', 'postgres', 'redis', 'kafka')
foreach ($image in $manifest.images) {
    if ($image.service -notin $services) { throw 'Unknown or duplicate candidate service.' }
    $services = @($services | Where-Object { $_ -ne $image.service })
    foreach ($field in @('desktopImageId', 'configDigest')) {
        if ($image.$field -cnotmatch '^sha256:[a-f0-9]{64}$') { throw "Invalid $field." }
    }
    # Select only identity and platform. Never dump Config.Env or credentials.
    $identity = & $DockerPath image inspect $image.reference --format '{{.Id}} {{.Os}}/{{.Architecture}}'
    if ($LASTEXITCODE -ne 0) { throw "Candidate image missing: $($image.service)." }
    if (($identity -join '').Trim() -cne "$($image.desktopImageId) linux/amd64") {
        throw "Candidate identity changed: $($image.service). Re-export and re-accept; do not update the expected ID blindly. This check targets the recorded Desktop store, not an EC2 import."
    }
    foreach ($kind in @('archive', 'report')) {
        $path = [IO.Path]::GetFullPath((Join-Path $repoRoot $image.$kind))
        $evidenceRoot = [IO.Path]::GetFullPath((Join-Path $repoRoot 'build/stage14-evidence')) + [IO.Path]::DirectorySeparatorChar
        if (-not $path.StartsWith($evidenceRoot, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Evidence path is outside the expected directory.'
        }
        $expectedHash = $image.($kind + 'Sha256')
        if ($expectedHash -cnotmatch '^[a-f0-9]{64}$' -or
            (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant() -cne $expectedHash) {
            throw "Candidate $kind checksum mismatch: $($image.service)."
        }
    }
    $report = Get-Content -Raw -LiteralPath (Join-Path $repoRoot $image.report) | ConvertFrom-Json
    if ($report.source.target.imageID -cne $image.configDigest -or -not $report.descriptor.db.status.valid) {
        throw "Candidate report identity/database mismatch: $($image.service)."
    }
    $blocking = @($report.matches | Where-Object { $_.vulnerability.severity -in @('Critical', 'High') })
    if ($blocking.Count -ne 0) { throw "Candidate report fails the high gate: $($image.service)." }
    Write-Output "CANDIDATE_EVIDENCE_OK=$($image.service)"
}
Write-Output 'DESKTOP_CANDIDATE_PREFLIGHT_OK (historical evidence only; deployment acceptance pending)'
