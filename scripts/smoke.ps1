param([switch]$RestartDatabase)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
function Get-LocalPort($name) {
    $override = [Environment]::GetEnvironmentVariable($name)
    if ($override) { return $override }
    return ((Get-Content .env | Where-Object { $_.StartsWith("$name=") }) -split '=')[1]
}
function Invoke-ProbeSql($sql) {
    $rows = docker compose exec -T postgres psql -U postgres -d lostlink -v ON_ERROR_STOP=1 -Atc $sql
    if ($LASTEXITCODE -ne 0 -or !$rows) { throw "SQL probe failed" }
    return $rows
}
function Assert-Ready {
    $status = Invoke-RestMethod "$web/api/v1/status" -TimeoutSec 12
    $disabled = (Get-LocalPort ML_ENABLED) -eq 'false'
    $expected = if ($disabled) { 0 } else { 2 }
    $state = if ($disabled) { 'disabled' } else { 'ready' }
    if ($status.database -ne $true -or $status.ml -ne $true -or $status.modelsLoaded -ne $expected -or $status.inference -ne $state) {
        throw "Unexpected status $($status | ConvertTo-Json)"
    }
}
$web = "http://127.0.0.1:$(Get-LocalPort WEB_PORT)"
$api = "http://127.0.0.1:$(Get-LocalPort API_PORT)"
$ml = "http://127.0.0.1:$(Get-LocalPort ML_PORT)"
$mail = "http://127.0.0.1:$(Get-LocalPort MAIL_PORT)"
$storage = "http://127.0.0.1:$(Get-LocalPort MINIO_PORT)"
docker compose config -q
if ($LASTEXITCODE) { throw 'Invalid Compose configuration' }
foreach ($url in @($web, "$web/swagger-ui/index.html", "$ml/docs", "$mail/readyz", "$web/register", "$storage/minio/health/ready")) {
    if ((Invoke-WebRequest $url -UseBasicParsing).StatusCode -ne 200) { throw $url }
}
foreach ($url in @("$api/actuator/health", "$api/actuator/health/readiness", "$ml/health")) {
    if ((Invoke-RestMethod $url).status -ne 'UP') { throw $url }
}
if (!(Invoke-RestMethod "$web/v3/api-docs").paths.'/api/v1/status'.get) { throw 'Missing OpenAPI operation' }
Assert-Ready
if (!(Invoke-RestMethod "$web/api/v1/auth/csrf").token) { throw 'Missing CSRF token' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='2' AND success") -ne '1') { throw 'V2 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='3' AND success") -ne '1') { throw 'V3 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='4' AND success") -ne '1') { throw 'V4 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='5' AND success") -ne '1') { throw 'V5 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='6' AND success") -ne '1') { throw 'V6 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='7' AND success") -ne '1') { throw 'V7 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='8' AND success") -ne '1') { throw 'V8 missing' }
if ((Invoke-ProbeSql "SELECT count(*) FROM flyway_schema_history WHERE version='9' AND success") -ne '1') { throw 'V9 missing' }
if ((docker compose exec -T redis redis-cli ping) -ne 'PONG') { throw 'Redis unavailable' }
foreach ($name in @('rabbit','worker')) {
    if ((docker compose ps --format '{{.Health}}' $name) -ne 'healthy') { throw "$name unavailable" }
}
if ((Invoke-ProbeSql "SELECT count(*) FROM categories") -lt 16) { throw 'Category catalog incomplete' }
if ((Invoke-ProbeSql "SELECT count(*) FROM roles WHERE name IN ('USER','ORGANIZATION_ADMIN','PLATFORM_ADMIN')") -ne '3') { throw 'Role catalog incomplete' }
Invoke-ProbeSql "SELECT extname,extversion FROM pg_extension WHERE extname IN ('postgis','vector') ORDER BY 1"
if ((Invoke-ProbeSql "SELECT ST_DWithin('POINT(0 0)'::geography,'POINT(0 0)'::geography,1) AND ('[1,2]'::vector <-> '[1,2]'::vector) = 0") -ne 't') { throw 'Extension operators failed' }
$history = "SELECT version,checksum,installed_on FROM flyway_schema_history WHERE version='1' AND success"
$before = Invoke-ProbeSql $history
Write-Output "Applied migration $before"
if ($RestartDatabase) {
    $boot = Invoke-ProbeSql 'SELECT pg_postmaster_start_time()'
    docker compose restart postgres
    if ($LASTEXITCODE) { throw 'Restart failed' }
    $deadline = (Get-Date).AddSeconds(100)
    do {
        Start-Sleep 3
        try { Assert-Ready; break }
        catch { if ((Get-Date) -gt $deadline) { throw } }
    } while ($true)
    if ((Invoke-ProbeSql 'SELECT pg_postmaster_start_time()') -eq $boot) { throw 'No restart detected' }
    if ((Invoke-ProbeSql $history) -ne $before) { throw 'Migration record changed' }
    Write-Output 'PostgreSQL restarted with original migration record and both extensions.'
}
Write-Output 'LostLink smoke checks passed.'
