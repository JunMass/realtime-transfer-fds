# Fast, in-memory failure-path tests. No Docker, containers or evidence writes.
$ErrorActionPreference = 'Stop'
$fdsScriptPath = Join-Path $PSScriptRoot 'Test-DeploymentCandidateImages.ps1'
$fdsFixture = Get-Content -Raw (Join-Path (Split-Path -Parent $PSScriptRoot) 'deploy/candidate-images.json') | ConvertFrom-Json

& {
    function Test-Path { param($LiteralPath, $PathType) return $true }
    function Get-Content {
        param([switch]$Raw, $LiteralPath)
        if ($LiteralPath.EndsWith('candidate-images.json')) {
            return ($fdsFixture | ConvertTo-Json -Depth 10)
        }
        $row = $fdsFixture.images | Where-Object {
            $LiteralPath.EndsWith($_.report.Replace('/', [IO.Path]::DirectorySeparatorChar))
        }
        $config = $row.configDigest
        if ($fdsCase -eq 'REPORT_ID') { $config = 'sha256:' + ('0' * 64) }
        $matches = @()
        if ($fdsCase -eq 'HIGH') { $matches = @(@{ vulnerability = @{ severity = 'High' } }) }
        return (@{
            source = @{ target = @{ imageID = $config } }
            descriptor = @{ db = @{ status = @{ valid = ($fdsCase -ne 'DB_INVALID') } } }
            matches = $matches
        } | ConvertTo-Json -Depth 10)
    }
    function Get-FileHash {
        param($LiteralPath, $Algorithm)
        foreach ($row in $fdsFixture.images) {
            foreach ($kind in @('archive', 'report')) {
                if ($LiteralPath.EndsWith($row.$kind.Replace('/', [IO.Path]::DirectorySeparatorChar))) {
                    $hash = $row.($kind + 'Sha256')
                    if ($fdsCase -eq 'HASH') { $hash = '0' * 64 }
                    return [pscustomobject]@{ Hash = $hash }
                }
            }
        }
        throw 'UNKNOWN_FAKE_HASH_PATH'
    }
    function Test-CandidateDocker {
        param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments)
        $global:LASTEXITCODE = 0
        $row = $fdsFixture.images | Where-Object { $_.reference -eq $Arguments[2] }
        $id = $row.desktopImageId
        $platform = 'linux/amd64'
        if ($fdsCase -eq 'TAG_CHANGED') { $id = 'sha256:' + ('0' * 64) }
        if ($fdsCase -eq 'PLATFORM') { $platform = 'linux/arm64' }
        if ($fdsCase -eq 'MISSING_IMAGE') { $global:LASTEXITCODE = 1; return }
        return "$id $platform"
    }
    foreach ($fdsCase in @('PASS', 'TAG_CHANGED', 'PLATFORM', 'MISSING_IMAGE', 'HASH', 'REPORT_ID', 'HIGH', 'DB_INVALID')) {
        $rejected = $false
        try { $null = & $fdsScriptPath -DockerPath 'Test-CandidateDocker' }
        catch { $rejected = $true }
        if (($fdsCase -eq 'PASS' -and $rejected) -or ($fdsCase -ne 'PASS' -and -not $rejected)) {
            throw "UNIT_CASE_FAILED=$fdsCase"
        }
        Write-Output "PREFLIGHT_UNIT_OK=$fdsCase"
    }
    Write-Output 'PREFLIGHT_UNIT_CASES=8'
}
