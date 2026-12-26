# For authorized local review only. No membership, evidence, media, coordinates or free text.
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
$out=(New-Item -ItemType Directory -Force '.local/ranking/reviewed').FullName
$query=@'
select json_build_object('query',lost_id,'candidate',found_id,
 'features',features,'label',label,'origin',origin,'left',null,'right',null)::text
from training_pairs order by lost_id,found_id
'@
$rows=@(docker compose exec -T postgres psql -X -U lostlink_app -d lostlink -v ON_ERROR_STOP=1 -Atc $query)
if ($LASTEXITCODE) {throw 'Export failed'}
$path=Join-Path $out ('review-'+[guid]::NewGuid()+'.jsonl')
[IO.File]::WriteAllLines($path,[string[]]$rows,[Text.UTF8Encoding]::new($false))
Write-Output "Exported $($rows.Count) candidate pairs to $path. Review object groups before training."
