# Build from a new plain directory when BuildKit cannot transfer OneDrive reparse points.
param([ValidateSet('backend','frontend','ml','worker','postgres','minio')][string[]]$Services=@('backend','frontend'))
$ErrorActionPreference='Stop'
$root = Split-Path $PSScriptRoot
$stage = Join-Path ([IO.Path]::GetTempPath()) ('lostlink-build-' + [guid]::NewGuid())
$inputs=@('docker-compose.yml','.dockerignore','backend/Dockerfile','backend/.dockerignore',
    'backend/.mvn','backend/mvnw','backend/pom.xml','backend/src',
    'frontend/Dockerfile','frontend/src','frontend/index.html','frontend/package.json','frontend/package-lock.json',
    'frontend/tsconfig.json','frontend/vite.config.ts','frontend/vitest.config.ts','infrastructure/nginx/nginx.conf')
if ($Services -contains 'ml') { $inputs += 'ml-service' }
if ($Services -contains 'worker') { $inputs += 'worker' }
if ($Services -contains 'minio') { $inputs += 'infrastructure/minio' }
if ($Services -contains 'postgres') { $inputs += 'infrastructure/postgres' }
foreach ($inputPath in $inputs) {
    $item=Get-Item -LiteralPath (Join-Path $root $inputPath) -Force
    $files=if ($item.PSIsContainer) {Get-ChildItem -LiteralPath $item.FullName -File -Recurse -Force} else {$item}
    foreach ($file in $files) {
        if ($file.Name -like '.env*' -or $file.Extension -eq '.pyc') {continue}
        $target=Join-Path $stage $file.FullName.Substring($root.Length+1)
        [void][IO.Directory]::CreateDirectory((Split-Path $target))
        [IO.File]::WriteAllBytes($target,[IO.File]::ReadAllBytes($file.FullName))
    }
}
Write-Output "Build inputs staged in $stage"
docker compose --env-file (Join-Path $root '.env') -f (Join-Path $stage 'docker-compose.yml') build @Services
if ($LASTEXITCODE) {throw 'Staged build failed'}
