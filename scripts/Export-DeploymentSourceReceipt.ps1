# Links an existing candidate to committed deployment inputs; no Docker/AWS calls.
[CmdletBinding()]
param([Parameter(Mandatory = $true)][string]$BundleDirectory)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$bundleRoot = [IO.Path]::GetFullPath((Join-Path $repoRoot 'build/deployment')) + [IO.Path]::DirectorySeparatorChar
$bundle = [IO.Path]::GetFullPath($BundleDirectory)
if (-not $bundle.StartsWith($bundleRoot, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Use an existing candidate directory inside build/deployment.'
}
$archive = Join-Path $bundle 'fds-candidate-deployment.tar.gz'
$expected = (Get-Content -LiteralPath ($archive + '.sha256') -Raw).Split(' ')[0]
if ($expected -cnotmatch '^[a-f0-9]{64}$' -or
    (Get-FileHash -LiteralPath $archive).Hash.ToLowerInvariant() -cne $expected) {
    throw 'Bundle checksum mismatch.'
}
$sourcePaths = @('compose.deploy.yml', 'compose.deploy.candidate.yml', 'deploy/candidate-images.json',
    'deploy/deployment.env.example', 'deploy/nginx.conf', 'deploy/images', '.github/grype.yaml',
    'scripts/Export-CandidateDeploymentBundle.ps1', 'scripts/Export-CandidateDeploymentBundle.Unit.ps1',
    'scripts/Export-DeploymentSourceReceipt.ps1', 'scripts/Test-DeploymentCandidateImages.ps1',
    'scripts/Test-DeploymentCandidateImages.Unit.ps1')
$commit = & git -C $repoRoot rev-parse HEAD
if ($LASTEXITCODE -ne 0 -or $commit -cnotmatch '^[a-f0-9]{40}$') { throw 'Cannot resolve HEAD.' }
& git -C $repoRoot diff --quiet $commit -- @sourcePaths
if ($LASTEXITCODE -ne 0) { throw 'Deployment inputs differ from HEAD.' }
$untracked = @(& git -C $repoRoot ls-files --others --exclude-standard -- @sourcePaths)
if ($LASTEXITCODE -ne 0 -or $untracked.Count -ne 0) { throw 'Uncommitted deployment inputs.' }
foreach ($path in $sourcePaths) {
    & git -C $repoRoot cat-file -e ($commit + ':' + $path)
    if ($LASTEXITCODE -ne 0) { throw "Source path not in commit: $path" }
}
# Compare configuration bytes with the actual tar, not its mutable payload directory.
$tar = (Get-Command tar.exe -ErrorAction Stop).Source
$configPaths = @('compose.deploy.yml', 'compose.deploy.candidate.yml', 'deploy/nginx.conf',
    'deploy/deployment.env.example', 'deploy/candidate-images.json', '.github/grype.yaml')
$output = Join-Path $repoRoot ('build/stage14-evidence/source-link-' + [guid]::NewGuid().ToString('N'))
$null = New-Item -ItemType Directory -Path $output
$sourceArchive = Join-Path $output 'deployment-inputs.tar'
& git -C $repoRoot archive --format=tar --output $sourceArchive $commit -- @sourcePaths
if ($LASTEXITCODE -ne 0) { throw 'Cannot archive committed deployment inputs.' }
$committedDirectory = Join-Path $output 'committed'
$null = New-Item -ItemType Directory -Path $committedDirectory
& $tar -xf $sourceArchive -C $committedDirectory @configPaths
if ($LASTEXITCODE -ne 0) { throw 'Cannot extract committed configuration.' }
& $tar -xf $archive -C $output @configPaths
if ($LASTEXITCODE -ne 0) { throw 'Cannot extract allowlisted bundle configuration.' }
$configuration = @()
foreach ($path in $configPaths) {
    $extracted = Join-Path $output $path
    if ((Get-Item -LiteralPath $extracted).Attributes -band [IO.FileAttributes]::ReparsePoint) {
        throw 'Refusing linked bundle input.'
    }
    $hash = (Get-FileHash -LiteralPath (Join-Path $committedDirectory $path)).Hash.ToLowerInvariant()
    if ((Get-FileHash -LiteralPath $extracted).Hash.ToLowerInvariant() -cne $hash) {
        throw "Bundle configuration differs from commit: $path"
    }
    $configuration += [ordered]@{ path = $path; sha256 = $hash }
}
$receipt = [ordered]@{
    formatVersion = 1; createdAtUtc = [DateTime]::UtcNow.ToString('o')
    status = 'LOCAL_SOURCE_LINK_ONLY_NOT_DEPLOYMENT_ACCEPTED'
    deploymentSourceCommit = $commit; bundleSha256 = $expected
    deploymentSourceArchiveSha256 = (Get-FileHash -LiteralPath $sourceArchive).Hash.ToLowerInvariant()
    committedPaths = $sourcePaths; matchedBundleConfiguration = $configuration
    limitations = @('Infrastructure images were built before this commit; committed recipes are not signed build attestations.',
        'Original bundle manifest and documentation retain their historical uncommitted state; this separate receipt supplements them.',
        'No rebuild, fresh scan, native import, backup, restore, service compatibility or deployment acceptance.')
}
$receiptPath = Join-Path $output 'source-receipt.json'
[IO.File]::WriteAllText($receiptPath, ($receipt | ConvertTo-Json -Depth 8) + "`n", [Text.UTF8Encoding]::new($false))
[pscustomobject]@{ Receipt = $receiptPath; SourceCommit = $commit; BundleSHA256 = $expected
    ReceiptSHA256 = (Get-FileHash -LiteralPath $receiptPath).Hash.ToLowerInvariant()
    ConfigurationMatches = $configuration.Count; Status = $receipt.status }
