param(
    [switch]$CreateCredentials,
    [switch]$PrepareOnly
)

# Local Windows demo only. Never changes .env, user-wide environment, or EC2.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if ($env:OS -ne 'Windows_NT') { throw 'This launcher requires Windows.' }
if ($MyInvocation.InvocationName -eq '.') { throw 'Run this script; do not dot-source it.' }
$fdsRepo = Split-Path -Parent $PSScriptRoot
$fdsCache = Join-Path (Split-Path -Parent $fdsRepo) ((Split-Path -Leaf $fdsRepo) + '-cache')
$fdsCredentials = Join-Path $fdsCache 'local-demo-credentials'

# Refuse links/junctions before creating secret files or changing their ACLs.
$fdsAncestor = $fdsCredentials
while ($fdsAncestor) {
    if (Test-Path -LiteralPath $fdsAncestor) {
        if ((Get-Item -Force -LiteralPath $fdsAncestor).Attributes -band [IO.FileAttributes]::ReparsePoint) {
            throw 'Credential path must not contain a link or junction.'
        }
    }
    $fdsAncestor = Split-Path -Parent $fdsAncestor
}
if (!(Test-Path -LiteralPath $fdsCredentials)) {
    if (!$CreateCredentials) { throw 'First run requires -CreateCredentials.' }
    New-Item -ItemType Directory -Path $fdsCredentials | Out-Null
}
if (!(Test-Path -LiteralPath $fdsCredentials -PathType Container)) { throw 'Credential directory is invalid.' }
$fdsUser = [Security.Principal.WindowsIdentity]::GetCurrent().User
$fdsSystem = [Security.Principal.SecurityIdentifier]::new('S-1-5-18')
function Set-FdsPrivateAcl($Path, $DesiredAcl) {
    $fdsExistingAcl = Get-Acl -LiteralPath $Path
    $fdsRules = @($fdsExistingAcl.Access)
    $fdsAllowedSids = @($fdsUser.Value, $fdsSystem.Value)
    $fdsValidRules = @($fdsRules | Where-Object {
        $_.AccessControlType -eq 'Allow' -and
        $_.IdentityReference.Translate([Security.Principal.SecurityIdentifier]).Value -in $fdsAllowedSids -and
        $_.FileSystemRights -eq [Security.AccessControl.FileSystemRights]::FullControl
    })
    # Already-private credentials are read without attempting unnecessary ownership/ACL changes.
    if ($fdsExistingAcl.AreAccessRulesProtected -and $fdsRules.Count -eq 2 -and $fdsValidRules.Count -eq 2 -and
        @($fdsValidRules.IdentityReference | ForEach-Object { $_.Translate([Security.Principal.SecurityIdentifier]).Value } | Select-Object -Unique).Count -eq 2) {
        return
    }
    Set-Acl -LiteralPath $Path -AclObject $DesiredAcl
}
$fdsAcl = [Security.AccessControl.DirectorySecurity]::new()
$fdsAcl.SetOwner($fdsUser)
$fdsAcl.SetAccessRuleProtection($true, $false)
foreach ($fdsSid in @($fdsUser, $fdsSystem)) {
    $fdsAcl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new(
        $fdsSid, 'FullControl', 'ContainerInherit, ObjectInherit', 'None', 'Allow'))
}
Set-FdsPrivateAcl $fdsCredentials $fdsAcl

$fdsHashes = @{}
$fdsRng = [Security.Cryptography.RandomNumberGenerator]::Create()
$fdsSha = [Security.Cryptography.SHA256]::Create()
try {
    foreach ($fdsRole in @('reader', 'operator')) {
        $fdsPath = Join-Path $fdsCredentials ($fdsRole + '.token')
        if (Test-Path -LiteralPath $fdsPath) {
            $fdsItem = Get-Item -Force -LiteralPath $fdsPath
            if ($fdsItem.PSIsContainer -or ($fdsItem.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                throw 'Credential file must be a regular file.'
            }
        } else {
            if (!$CreateCredentials) { throw 'A credential file is missing; use -CreateCredentials to prepare it.' }
            $fdsBytes = New-Object byte[] 32
            $fdsRng.GetBytes($fdsBytes)
            $fdsToken = [BitConverter]::ToString($fdsBytes).Replace('-', '').ToLowerInvariant()
            # Generated secret data, not tracked source. Parent ACL is already restricted.
            $fdsStream = [IO.File]::Open($fdsPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
            try {
                $fdsEncoded = [Text.Encoding]::ASCII.GetBytes($fdsToken)
                $fdsStream.Write($fdsEncoded, 0, $fdsEncoded.Length)
            } finally { $fdsStream.Dispose() }
        }
        $fdsFileAcl = [Security.AccessControl.FileSecurity]::new()
        $fdsFileAcl.SetOwner($fdsUser)
        $fdsFileAcl.SetAccessRuleProtection($true, $false)
        foreach ($fdsSid in @($fdsUser, $fdsSystem)) {
            $fdsFileAcl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new($fdsSid, 'FullControl', 'Allow'))
        }
        Set-FdsPrivateAcl $fdsPath $fdsFileAcl
        $fdsToken = [IO.File]::ReadAllText($fdsPath).Trim()
        if ($fdsToken -cnotmatch '^[a-f0-9]{64}$') { throw 'Invalid local credential; not overwritten.' }
        $fdsHashes[$fdsRole] = [BitConverter]::ToString($fdsSha.ComputeHash([Text.Encoding]::ASCII.GetBytes($fdsToken))).Replace('-', '').ToLowerInvariant()
    }
} finally {
    $fdsRng.Dispose(); $fdsSha.Dispose(); $fdsToken = $null; $fdsBytes = $null; $fdsEncoded = $null
}
if ($fdsHashes.reader -eq $fdsHashes.operator) { throw 'Reader and operator credentials must differ.' }
Write-Output "CREDENTIALS_READY=$fdsCredentials"
if ($PrepareOnly) { return }

$fdsSaved = @{}
try {
    foreach ($fdsRole in @('reader', 'operator')) {
        $fdsName = 'DEMO_' + $fdsRole.ToUpperInvariant() + '_TOKEN_SHA256'
        $fdsSaved[$fdsName] = [Environment]::GetEnvironmentVariable($fdsName, 'Process')
        [Environment]::SetEnvironmentVariable($fdsName, $fdsHashes[$fdsRole], 'Process')
    }
    $fdsArgs = '--spring.profiles.active=local --server.address=127.0.0.1 --server.port=8080 ' +
        '--app.kafka.consumer.transfer-command.enabled=false --app.fds.aggregation.enabled=false ' +
        '--app.fds.recovery.enabled=false --app.fds.manual.enabled=false --app.notification.enabled=false ' +
        '--app.notification.dispatch.enabled=false --app.notification.manual.enabled=false'
    Write-Output 'WORKERS_DISABLED: Consumer/FDS/notification workers disabled; authenticated API writes remain available.'
    & (Join-Path $PSScriptRoot 'Invoke-LocalGradle.ps1') bootRun "--args=$fdsArgs" --console=plain
} finally {
    foreach ($fdsName in $fdsSaved.Keys) {
        [Environment]::SetEnvironmentVariable($fdsName, $fdsSaved[$fdsName], 'Process')
    }
    $fdsHashes.Clear()
}
