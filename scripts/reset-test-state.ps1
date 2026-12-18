param(
    [switch]$IncludeNotifications,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $repoRoot '.env'

# Load .env values if present
$envVars = @{}
if (Test-Path $envFile) {
    Get-Content $envFile | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
        $name, $value = $_ -split '=', 2
        $envVars[$name.Trim()] = $value.Trim()
    }
}

$pgContainer = if ($envVars['PG_CONTAINER']) { $envVars['PG_CONTAINER'] } else { 'linkedindataextractor-postgres' }
$redisContainer = if ($envVars['REDIS_CONTAINER']) { $envVars['REDIS_CONTAINER'] } else { 'simplens-infra-redis' }
$dbUser = if ($envVars['SUPABASE_DB_USER']) { $envVars['SUPABASE_DB_USER'] } else { 'postgres' }
$dbName = if ($envVars['SUPABASE_DB_NAME']) { $envVars['SUPABASE_DB_NAME'] } else { 'postgres' }

$sqlStatements = @(
    'DELETE FROM position;',
    'DELETE FROM notes;',
    'DELETE FROM company;',
    'DELETE FROM alumni;',
    'DELETE FROM outbox;',
    'UPDATE linked_in_accounts SET consecutive_errors = 0, blocked = FALSE, blocked_at = NULL, blocked_reason = NULL;'
)

if ($IncludeNotifications) {
    $sqlStatements += 'DELETE FROM notifications;'
}

$sql = ($sqlStatements -join ' ')

Write-Host "Target PostgreSQL container: $pgContainer (db=$dbName, user=$dbUser)"
Write-Host "Target Redis container:      $redisContainer"

if ($DryRun) {
    Write-Host "`n[DryRun] Would execute SQL:`n$sql"
    Write-Host "`n[DryRun] Would delete Redis keys matching: lpe:ratelimit:*, lpe:circuit:*, linkedin:profile-jobs, linkedin:profile-results"
    exit 0
}

Write-Host "`nCleaning PostgreSQL test tables..."
podman exec -i $pgContainer psql -U $dbUser -d $dbName -v ON_ERROR_STOP=1 -c $sql
if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL cleanup failed with exit code $LASTEXITCODE"
}

Write-Host "`nCleaning Redis rate-limit, circuit-breaker, and stream keys..."
$lua = "local deleted = 0; for _, p in ipairs({'lpe:ratelimit:*', 'lpe:circuit:*'}) do local cursor = '0'; repeat local res = redis.call('SCAN', cursor, 'MATCH', p, 'COUNT', 500); cursor = res[1]; for _, k in ipairs(res[2]) do deleted = deleted + redis.call('DEL', k) end until cursor == '0' end; deleted = deleted + redis.call('DEL', 'linkedin:profile-jobs', 'linkedin:profile-results'); return deleted"

$deletedCount = podman exec $redisContainer redis-cli EVAL $lua 0
if ($LASTEXITCODE -ne 0) {
    throw "Redis cleanup failed with exit code $LASTEXITCODE"
}

Write-Host "Deleted $deletedCount Redis key(s)."
Write-Host "`nDone. Admin, LinkedIn accounts, routing chains, and settings were preserved."
