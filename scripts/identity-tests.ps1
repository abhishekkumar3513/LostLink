$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
Push-Location $root
try {
    Get-Content .env | Where-Object { $_ -match '^(METRICS_SECRET|REDIS_PORT|REDIS_PASSWORD|POSTGRES_PASSWORD|APP_PASSWORD|DB_PORT|JWT_SECRET|HANDOVER_SECRET|MINIO_USER|MINIO_PASSWORD|MINIO_PORT|ML_SECRET|ML_PORT)=' } | ForEach-Object {
        $name, $value = $_ -split '=', 2
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
    $env:DB_URL = "jdbc:postgresql://127.0.0.1:$($env:DB_PORT)/lostlink"
    $env:MINIO_URL = "http://127.0.0.1:$($env:MINIO_PORT)"
    $env:ML_URL = "http://127.0.0.1:$($env:ML_PORT)"
    $env:MATCH_SCAN = 'false'
    Set-Location backend
    .\mvnw.cmd -B -ntp "-Dtest=*Test,*IT" test
    if ($LASTEXITCODE) { throw 'Identity checks failed' }
} finally {
    Pop-Location
}
