param(
    [string]$StorageRoot,
    [Parameter(Position = 0, ValueFromRemainingArguments = $true)]
    [string[]]$GradleArguments = @('--version')
)

# Windows local builds only. Keep the standard Wrapper and CI/Linux unchanged.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if ($env:OS -ne 'Windows_NT') { throw 'Use ./gradlew directly on Linux/macOS.' }
if ($MyInvocation.InvocationName -eq '.') { throw 'Run this script normally; do not dot-source it.' }

$fdsRepoRoot = Split-Path -Parent $PSScriptRoot
if (-not $StorageRoot) {
    $StorageRoot = Join-Path (Split-Path -Parent $fdsRepoRoot) ((Split-Path -Leaf $fdsRepoRoot) + '-cache')
}
if ($StorageRoot -notmatch '^[A-Za-z]:[\\/]') {
    throw 'StorageRoot must be an absolute local drive path.'
}
$fdsStorageRoot = [IO.Path]::GetFullPath($StorageRoot)
$fdsGradleHome = Join-Path $fdsStorageRoot 'gradle'
$fdsTempRoot = Join-Path $fdsStorageRoot 'tmp'

# Do not silently discard an existing JVM setting or print potentially secret options.
foreach ($fdsOptionName in @('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS', 'JAVA_OPTS', 'GRADLE_OPTS')) {
    $fdsOptions = [Environment]::GetEnvironmentVariable($fdsOptionName, 'Process')
    if ($fdsOptions -and $fdsOptions.Contains('java.io.tmpdir')) {
        throw 'An existing JVM temporary-directory override needs review before using local build storage.'
    }
}
foreach ($fdsDirectory in @($fdsGradleHome, $fdsTempRoot)) {
    if (-not (Test-Path -LiteralPath $fdsDirectory -PathType Container)) {
        New-Item -ItemType Directory -Path $fdsDirectory -Force | Out-Null
    }
}

$fdsSavedEnvironment = @{}
foreach ($fdsVariable in @('GRADLE_USER_HOME', 'TEMP', 'TMP')) {
    $fdsSavedEnvironment[$fdsVariable] = [Environment]::GetEnvironmentVariable($fdsVariable, 'Process')
}
$fdsLocationPushed = $false
try {
    $env:GRADLE_USER_HOME = $fdsGradleHome
    $env:TEMP = $fdsTempRoot
    $env:TMP = $fdsTempRoot
    Push-Location -LiteralPath $fdsRepoRoot
    $fdsLocationPushed = $true
    Write-Output "GRADLE_USER_HOME=$fdsGradleHome"
    Write-Output "BUILD_TEMP=$fdsTempRoot"
    & (Join-Path $fdsRepoRoot 'gradlew.bat') @GradleArguments
    $fdsGradleExit = $LASTEXITCODE
    if ($fdsGradleExit -ne 0) { throw "Gradle exited with code $fdsGradleExit." }
}
finally {
    if ($fdsLocationPushed) { Pop-Location }
    foreach ($fdsVariable in $fdsSavedEnvironment.Keys) {
        if ($null -eq $fdsSavedEnvironment[$fdsVariable]) {
            [Environment]::SetEnvironmentVariable($fdsVariable, [NullString]::Value, 'Process')
        }
        else {
            [Environment]::SetEnvironmentVariable($fdsVariable, $fdsSavedEnvironment[$fdsVariable], 'Process')
        }
    }
}
