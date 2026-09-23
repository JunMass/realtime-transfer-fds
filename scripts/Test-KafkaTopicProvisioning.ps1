# Fast script tests: docker is a local function double; no Docker or Kafka process is invoked.
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$topicTestState = @{}
$initializer = Join-Path $PSScriptRoot 'Initialize-KafkaTopics.ps1'

function docker {
    $global:LASTEXITCODE = 0
    $arguments = @($args)
    if ($topicTestState.Fail) { $global:LASTEXITCODE = 1; return 'simulated failure' }
    if ($arguments -contains '--alter' -or $arguments -contains '--delete') { throw 'Unexpected mutation' }
    if ($arguments -contains '--list') { return @($topicTestState.Topics.Keys) }
    $nameIndex = [array]::IndexOf($arguments, '--topic')
    if ($nameIndex -lt 0) { $nameIndex = [array]::IndexOf($arguments, '--entity-name') }
    $name = $arguments[$nameIndex + 1]
    if ($arguments -contains '--create') {
        $topicTestState.Created++
        $retention = if ($name -eq 'transfer-command') { '604800000' } else { '1209600000' }
        foreach ($required in @('--if-not-exists', 'cleanup.policy=delete', "retention.ms=$retention", 'retention.bytes=-1')) {
            if ($arguments -notcontains $required) { throw "Missing create argument: $required" }
        }
        $topicTestState.Topics[$name] = $retention
        return
    }
    if ($arguments -contains '/opt/kafka/bin/kafka-topics.sh') {
        return "Topic: $name PartitionCount: $($topicTestState.Partitions) ReplicationFactor: 1 Configs:"
    }
    return "Dynamic configs for topic $name are:`n  cleanup.policy=delete sensitive=false`n  retention.ms=$($topicTestState.Topics[$name]) sensitive=false`n  retention.bytes=-1 sensitive=false"
}

function Reset-TestState {
    $topicTestState.Clear()
    $topicTestState.Topics = @{}
    $topicTestState.Created = 0
    $topicTestState.Partitions = 3
    $topicTestState.Fail = $false
}

function Assert-Fails {
    param([scriptblock]$Action, [string]$MessagePattern)
    $caught = $null
    try { & $Action } catch { $caught = $_.Exception.Message }
    if ($null -eq $caught -or $caught -notlike $MessagePattern) { throw "Expected failure: $MessagePattern; got: $caught" }
}

Reset-TestState
& $initializer
if ($topicTestState.Created -ne 2) { throw 'Expected two created topics' }
& $initializer
if ($topicTestState.Created -ne 2) { throw 'Repeat invocation must not create topics again' }
& $initializer -CheckOnly
if ($topicTestState.Created -ne 2) { throw 'CheckOnly must not create topics' }

Reset-TestState
Assert-Fails { & $initializer -CheckOnly } '*Missing topic*'
if ($topicTestState.Created -ne 0) { throw 'CheckOnly created a missing topic' }

Reset-TestState
$topicTestState.Topics['transfer-command-dlt'] = '1'
Assert-Fails { & $initializer } '*retention.ms=1209600000*'
if ($topicTestState.Created -ne 0) { throw 'Created a topic before existing topic validation' }

Reset-TestState
$topicTestState.Topics['transfer-command'] = '604800000'
$topicTestState.Partitions = 1
Assert-Fails { & $initializer } '*3 partitions*'
if ($topicTestState.Created -ne 0) { throw 'Partition mismatch must not create topics' }

Reset-TestState
$topicTestState.Fail = $true
Assert-Fails { & $initializer } '*Kafka command failed*'
if ($topicTestState.Created -ne 0) { throw 'Command failure must stop provisioning' }
Write-Host 'PASS: 7 script scenarios; no Docker/Kafka invocation.'
