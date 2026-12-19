[CmdletBinding()]
param([switch]$CheckOnly)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$repositoryPath = Split-Path -Parent $PSScriptRoot
$composePath = Join-Path $repositoryPath 'docker-compose.yml'
# Keep partitions and retention aligned with the kafka-topics service in compose.quickstart.yml.
$topicPlans = @(
    @{ Name = 'transfer-command'; Retention = '604800000' },
    @{ Name = 'transfer-command-dlt'; Retention = '1209600000' }
)

function Invoke-KafkaTool {
    param([string]$Tool, [string[]]$ToolArguments)
    $output = & docker compose --project-directory $repositoryPath -f $composePath exec -T kafka "/opt/kafka/bin/$Tool" --bootstrap-server kafka:9092 @ToolArguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "Kafka command failed ($Tool, exit $LASTEXITCODE). Check Docker, Kafka health and permissions; no automatic repair was attempted."
    }
    return ($output -join "`n")
}

function Assert-TopicConfiguration {
    param([hashtable]$Plan)
    $description = Invoke-KafkaTool 'kafka-topics.sh' @('--describe', '--topic', $Plan.Name)
    if ($description -notmatch 'PartitionCount:\s*3\s+ReplicationFactor:\s*1(?:\s|$)') {
        throw "Topic $($Plan.Name) must have 3 partitions and replication factor 1. Existing topics will not be altered or deleted."
    }
    $configuration = Invoke-KafkaTool 'kafka-configs.sh' @('--describe', '--entity-type', 'topics', '--entity-name', $Plan.Name)
    $expected = @{ 'cleanup.policy' = 'delete'; 'retention.ms' = $Plan.Retention; 'retention.bytes' = '-1' }
    foreach ($key in $expected.Keys) {
        # Require explicit topic-level overrides, not inherited broker defaults.
        $pattern = '(?m)^\s*' + [regex]::Escape($key) + '=' + [regex]::Escape($expected[$key]) + '(?=\s|$)'
        if ($configuration -notmatch $pattern) {
            throw "Topic $($Plan.Name) must explicitly configure $key=$($expected[$key]). Review the runbook; no settings were changed."
        }
    }
}

$topicList = Invoke-KafkaTool 'kafka-topics.sh' @('--list')
$existing = @($topicList -split '\r?\n' | ForEach-Object { $_.Trim() })

# Validate every existing topic before creating anything; a mismatch is not permission to repair it.
foreach ($plan in $topicPlans) {
    if ($existing -contains $plan.Name) {
        Assert-TopicConfiguration $plan
    } elseif ($CheckOnly) {
        throw "Missing topic $($plan.Name). CheckOnly never creates topics."
    }
}

if (-not $CheckOnly) {
    foreach ($plan in $topicPlans) {
        if ($existing -notcontains $plan.Name) {
            $null = Invoke-KafkaTool 'kafka-topics.sh' @(
                '--create', '--if-not-exists', '--topic', $plan.Name,
                '--partitions', '3', '--replication-factor', '1',
                '--config', 'cleanup.policy=delete',
                '--config', "retention.ms=$($plan.Retention)", '--config', 'retention.bytes=-1'
            )
            Write-Host "Created or concurrently created: $($plan.Name)"
        }
    }
}

foreach ($plan in $topicPlans) {
    Assert-TopicConfiguration $plan
    Write-Host "Verified: $($plan.Name) (partitions=3, replication=1, retention.ms=$($plan.Retention))"
}
