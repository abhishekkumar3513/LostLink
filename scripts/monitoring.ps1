$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
function Get-MonitorSetting($name) {
    ((Get-Content .env | Where-Object {$_.StartsWith("$name=")}) -split '=',2)[1]
}
$prom="http://127.0.0.1:$(Get-MonitorSetting PROMETHEUS_PORT)"
$graf="http://127.0.0.1:$(Get-MonitorSetting GRAFANA_PORT)"
$api="http://127.0.0.1:$(Get-MonitorSetting API_PORT)"
$deadline=(Get-Date).AddSeconds(65)
do {
    $targets=(Invoke-RestMethod "$prom/api/v1/targets").data.activeTargets
    if (@($targets|Where-Object health -eq 'up').Count -eq 2) {break}
    if ((Get-Date) -gt $deadline) {throw 'Expected healthy application and broker targets'}
    Start-Sleep -Seconds 3
} while ($true)
try {
    Invoke-WebRequest "$api/actuator/prometheus" -UseBasicParsing | Out-Null
    throw 'Public metrics request succeeded'
} catch {
    if ([int]$_.Exception.Response.StatusCode -notin 401,403) {throw}
}
$creds=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("admin:$(Get-MonitorSetting GRAFANA_PASSWORD)"))
$headers=@{Authorization="Basic $creds"}
$dashboard=(Invoke-RestMethod "$graf/api/dashboards/uid/lostlink-ops" -Headers $headers).dashboard
if($dashboard.panels.Count -ne 12) {throw 'Dashboard missing panels'}
$source=Invoke-RestMethod "$graf/api/datasources/uid/lostlink-prom/health" -Headers $headers
if($source.status -ne 'OK'){throw 'Grafana datasource check failed'}
foreach ($panel in $dashboard.panels) {
    $query=[uri]::EscapeDataString($panel.targets[0].expr)
    $response=Invoke-RestMethod "$prom/api/v1/query?query=$query"
    if ($response.status -ne 'success') {throw "Invalid query $($panel.title)"}
    Write-Output "$($panel.title) returned $($response.data.result.Count) series"
}
Write-Output 'Monitoring checks passed.'
