$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$path = Join-Path $root '.env'
function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [BitConverter]::ToString($bytes).Replace('-', '')
}
$existing = if (Test-Path $path) { Get-Content $path }
$missing = Get-Content (Join-Path $root '.env.example') | Where-Object {
    $key = ($_ -split '=')[0]
    !($existing -match "^$key=")
} | ForEach-Object {
    if ($_ -match '_(PASSWORD|SECRET)=$') { $_ + (New-LocalSecret) } else { $_ }
}
if ($missing) { Add-Content -Encoding ascii -Path $path -Value $missing }
