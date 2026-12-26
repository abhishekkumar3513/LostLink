param([switch]$Reviewed)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
$folder=if ($Reviewed) {'reviewed'} else {'synthetic'}
$out=(New-Item -ItemType Directory -Force ".local/ranking/$folder").FullName
$code=(Resolve-Path ml-service/ranking).Path
$identity=@()
if ($IsLinux) { $identity=@('--user', "$(id -u):$(id -g)") }
$mode=@(if ($Reviewed) {@('--input','/out/reviewed.jsonl')} else {'--synthetic'})
docker compose run --rm --no-deps -T -v "${code}:/code:ro" -v "${out}:/out" -w /code -e OPENBLAS_NUM_THREADS=1 ml python -B -m unittest test_training
if ($LASTEXITCODE) {throw 'Dataset checks failed'}
docker compose run --rm --no-deps -T @identity -v "${code}:/code:ro" -v "${out}:/out" -w /code -e OPENBLAS_NUM_THREADS=1 ml python -B train.py @mode --out /out
if ($LASTEXITCODE) {throw 'Offline training failed'}
