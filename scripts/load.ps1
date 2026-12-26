param([ValidateRange(1,6)][int]$Users=2,[ValidateRange(1,10)][int]$Rounds=3)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
Set-Location $root
$jar=Join-Path $root '.local/apache-jmeter-5.6.3/bin/ApacheJMeter.jar'
if (!(Test-Path $jar)) { throw 'Run scripts/get-jmeter.ps1 first' }
function Get-BenchPort($name) { [int](((Get-Content .env | Where-Object {$_.StartsWith("$name=")}) -split '=')[1]) }
$web=Get-BenchPort WEB_PORT
$api="http://127.0.0.1:$web/api/v1/auth"
$mail="http://127.0.0.1:$(Get-BenchPort MAIL_PORT)/api/v1"
$session=New-Object Microsoft.PowerShell.Commands.WebRequestSession
function Invoke-BenchAuth($path,$body) {
    $csrf=(Invoke-RestMethod "$api/csrf" -WebSession $session).token
    Invoke-RestMethod "$api/$path" -Method Post -WebSession $session -Headers @{'X-XSRF-TOKEN'=$csrf} -ContentType application/json -Body ($body|ConvertTo-Json)
}
$email="bench-$([guid]::NewGuid())@example.test"
$password=[guid]::NewGuid().ToString()
Invoke-BenchAuth register @{email=$email; password=$password; displayName='Load fixture'} | Out-Null
for($attempt=0;$attempt -lt 20;$attempt++) {
    $messages=(Invoke-RestMethod "$mail/search?query=to:$email").messages
    if($messages.Count) {break}
    Start-Sleep -Milliseconds 500
}
if(!$messages.Count) {throw 'No verification message'}
$text=(Invoke-RestMethod "$mail/message/$($messages[0].ID)").Text
if ($text -notmatch 'verify#([\w-]+)') {throw 'No verification link'}
Invoke-BenchAuth verify @{token=$Matches[1]} | Out-Null
$env:LL_BENCH_ACCESS=(Invoke-BenchAuth login @{email=$email; password=$password}).accessToken
$run=Join-Path $root ".local/load-$([guid]::NewGuid())"
Push-Location performance
try {
    java -Xmx256m -jar $jar -n -t lostlink.jmx -j "$run.log" -l "$run.csv" "-JwebPort=$web" "-Jusers=$Users" "-Jrounds=$Rounds" -Jjmeter.save.saveservice.response_message=false
    if ($LASTEXITCODE) { throw 'JMeter failed' }
    $all=Import-Csv "$run.csv"
    if (@($all|Where-Object label -eq 'Warmup').Count -ne $Users -or ($all|Where-Object success -ne 'true')) {throw 'Sample failure, inspect the local CSV'}
    $rows=$all|Where-Object label -ne 'Warmup'
    $rows | Group-Object label | ForEach-Object {
        $times=@($_.Group|ForEach-Object {[int]$_.elapsed}|Sort-Object)
        [pscustomobject]@{Sampler=$_.Name; Samples=$times.Count; MedianMs=$times[[math]::Ceiling($times.Count*.5)-1]; P95Ms=$times[[math]::Ceiling($times.Count*.95)-1]}
    } | Format-Table
    $start=($rows|ForEach-Object {[long]$_.timeStamp}|Measure-Object -Minimum).Minimum
    $end=($rows|ForEach-Object {[long]$_.timeStamp+[int]$_.elapsed}|Measure-Object -Maximum).Maximum
    Write-Output "Elapsed $($end-$start) ms. Results $run.csv"
    if($rows.Count -ne 7*$Users*$Rounds -or ($rows|Where-Object success -ne 'true')) {throw 'Missing or unsuccessful samples'}
} finally {
    Pop-Location
    Remove-Item Env:LL_BENCH_ACCESS
    Invoke-BenchAuth logout @{} | Out-Null
}
