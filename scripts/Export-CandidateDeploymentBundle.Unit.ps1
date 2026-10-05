# Pure validation tests; no archive, Docker, network or deployment mutations.
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Export-CandidateDeploymentBundle.ps1')

& {
    function Get-Content { param($LiteralPath, [switch]$Raw) return $fdsFixtureJson }
    function Get-FileHash { param($LiteralPath, $Algorithm) return [pscustomobject]@{ Hash = ('a' * 64) } }
    $config = 'sha256:' + ('b' * 64)
    foreach ($case in @('PASS', 'CONFIG', 'DB', 'HIGH', 'ONLY_FIXED', 'WONTFIX', 'VEX', 'EXCLUDE', 'IGNORE', 'TOOL')) {
        $fixture = @{
            source = @{ target = @{ imageID = $config } }
            matches = @()
            descriptor = @{
                name = 'grype'; version = '0.118.0'
                db = @{ status = @{ valid = $true; built = '2026-10-04T08:11:47Z'; schemaVersion = 'v6.1.10' } }
                configuration = @{
                    'only-fixed' = $false; 'only-notfixed' = $false; 'ignore-wontfix' = ''
                    'fail-on-severity' = 'high'; platform = 'linux/amd64'
                    'vex-documents' = @(); exclude = @()
                    ignore = @(@{ 'match-type' = 'exact-indirect-match' })
                }
            }
        }
        switch ($case) {
            'CONFIG' { $fixture.source.target.imageID = 'sha256:' + ('c' * 64) }
            'DB' { $fixture.descriptor.db.status.valid = $false }
            'HIGH' { $fixture.matches = @(@{ vulnerability = @{ severity = 'High' } }) }
            'ONLY_FIXED' { $fixture.descriptor.configuration.'only-fixed' = $true }
            'WONTFIX' { $fixture.descriptor.configuration.'ignore-wontfix' = 'all' }
            'VEX' { $fixture.descriptor.configuration.'vex-documents' = @('exception.json') }
            'EXCLUDE' { $fixture.descriptor.configuration.exclude = @('/app') }
            'IGNORE' { $fixture.descriptor.configuration.ignore = @(@{ 'match-type' = 'custom' }) }
            'TOOL' { $fixture.descriptor.version = 'other' }
        }
        $fdsFixtureJson = $fixture | ConvertTo-Json -Depth 12
        $rejected = $false
        try { $null = Get-CandidateScanFacts -ReportPath 'memory' -ExpectedConfig $config }
        catch { $rejected = $true }
        if (($case -eq 'PASS' -and $rejected) -or ($case -ne 'PASS' -and -not $rejected)) {
            throw "SCAN_VALIDATION_UNIT_FAILED=$case"
        }
        Write-Output "SCAN_VALIDATION_UNIT_OK=$case"
    }
    $goodMembers = @(('blobs/sha256/' + ('a' * 64)), (('b' * 64) + '.json'))
    foreach ($member in $goodMembers) { Assert-CandidateConfigMember $member }
    foreach ($member in @('../../secrets', '/etc/passwd')) {
        $rejected = $false
        try { Assert-CandidateConfigMember $member } catch { $rejected = $true }
        if (-not $rejected) { throw 'CONFIG_PATH_UNIT_FAILED' }
    }
    Write-Output 'EXPORT_VALIDATION_UNIT_CASES=14'
}
