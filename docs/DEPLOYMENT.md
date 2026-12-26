# LostLink deployment and operations

## Local deployment

Use Docker Desktop with Linux containers and PowerShell. From a fresh clone, run the following in the root. The initial build requires network access for base images, packages and the pinned ML models.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose --profile monitoring config -q
docker compose up -d --build --wait
docker compose --profile monitoring up -d --wait prometheus grafana
docker compose --profile monitoring ps
Invoke-RestMethod http://localhost:8000/health
```

On a synced folder use the [OneDrive build commands](DOCKER_SETUP.md). After building the images, start with --no-build. Wait for inference ready and two loaded models before running matching tests. Run scripts/smoke.ps1 and scripts/monitoring.ps1 from PowerShell. [Troubleshooting](TROUBLESHOOTING.md) covers common failures. Use docker compose --profile monitoring stop to preserve containers and volumes.

For development run the services first. Java changes can be checked with scripts/identity-tests.ps1 on Java 21, frontend changes with npm.cmd ci, npm.cmd run lint, npm.cmd test and npm.cmd run build from frontend on Node 24. For an integrated test use the same-origin Compose web address after rebuilding changed services. Keep the database and broker on the private Compose network.

## Configuration and storage

* scripts/setup.ps1 appends missing template keys to .env, generating random secrets. Keep the same values across restarts. Never publish .env, review exports, dumps or model files. A blank existing value needs operator correction. Do not regenerate a live database password just by editing .env.
* DB_PORT, APP_PASSWORD and POSTGRES_PASSWORD govern local database access. The bootstrap role creates extensions and runs Flyway. Spring uses lostlink_app for business queries. Never change the checksum of an applied migration. Inspect flyway_schema_history, take a backup and add the next numbered migration. Hibernate validates the mapped schema.
* JWT_SECRET, HANDOVER_SECRET and COOKIE_SECURE control identity and handover. Enable secure cookies behind HTTPS. WEB_PORT, API_PORT and ALLOWED_ORIGINS must agree with the deployment origin. The current Compose stack derives WEB_ORIGIN from WEB_PORT unless explicitly set. Map any new origin configuration into the backend service environment.
* ML_ENABLED, ML_PORT, ML_SECRET and MATCH_* control inference and ranking. The models volume holds the revisions listed in ml-service/cache_models.py. The CPU service starts before downloads finish. ML_ENABLED=false supports development without inference. It does not satisfy the full suite.
* RABBIT_PASSWORD and WORKER_SECRET protect messaging and input retrieval. REDIS_PASSWORD, REDIS_PORT and CATALOG_TTL configure disposable public catalog caching. MinIO stores photos and proof in the photos volume. Mailpit receives fictional verification messages locally.
* The optional monitoring profile requires METRICS_SECRET and GRAFANA_PASSWORD. The initial Grafana account is admin. Read the generated password privately in .env. Grafana persists its account database in grafdata. Changing .env after first startup does not reset that account. Prometheus uses promdata, seven-day retention and a 512 MB size limit. See [monitoring](MONITORING.md).

## Backup and restore runbook

Use a private encrypted backup location outside the repository. Quiesce writers, allow current work to settle, then stop frontend, backend and worker before coordinating database and storage snapshots. Pause RabbitMQ and MinIO before taking any offline volume copies. Schedule downtime for a real backup. Example PostgreSQL export with postgres running and writers stopped, from the root in PowerShell, using an existing secure backup directory.

```powershell
$stamp = Get-Date -Format yyyyMMdd-HHmmss
$backup = Join-Path $env:LOSTLINK_BACKUP_DIR "lostlink-$stamp.dump"
docker compose exec -T postgres pg_dump -U postgres -d lostlink -Fc -f "/tmp/lostlink-$stamp.dump"
if ($LASTEXITCODE) { throw 'Dump failed' }
docker compose exec -T postgres pg_restore --list "/tmp/lostlink-$stamp.dump"
docker compose cp "postgres:/tmp/lostlink-$stamp.dump" $backup
if ($LASTEXITCODE) { throw 'Copy failed' }
Get-FileHash $backup -Algorithm SHA256
```

The command leaves a temporary copy in the container. Manage it under your backup retention policy. Preserve the matching photos snapshot, version-controlled code, configuration and secret versions separately. Record broker definitions and pending messages using a consistent broker backup. Preserve the broker node name and cookie when restoring its data. Redis can be rebuilt. Dashboards are provisioned from source. Resume the original services once the snapshot is complete.

Restore into an isolated environment with separate ports, volumes, broker and Mailpit. Use the same PostgreSQL major version and extension image, initialize lostlink_app with the project bootstrap script, and restore into an empty test database before starting Spring. The following assumes a separate restore project whose postgres service is already initialized. Replace the path with the selected dump. Do not aim these commands at an existing working database.

```powershell
docker compose -p lostlinkrestore cp $backup postgres:/tmp/restore.dump
docker compose -p lostlinkrestore exec -T postgres createdb -U postgres restore_check
docker compose -p lostlinkrestore exec -T postgres pg_restore -U postgres --exit-on-error -d restore_check /tmp/restore.dump
docker compose -p lostlinkrestore exec -T postgres psql -U postgres -d restore_check -c "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank"
```

Restore the paired object and broker snapshots to the isolated volumes. Configure the isolated backend to use restore_check, verify extensions, row counts, permissions, asset retrieval and job reconciliation before allowing writes. Verify key continuity, prevent duplicate external mail and run recovery checks with fictional data. Fresh migrations were tested. Full backup restoration has not been rehearsed.

## CI and release boundary

.github/workflows/verify.yml runs frontend lint, unit tests and production build, all Compose builds including Python and worker tests, a temporary stack, Maven integration packaging, ranking evaluation, browser tests, smoke and dashboard checks. Dependency caches use Maven and npm lock inputs. It generates disposable credentials per run with read-only repository permissions. It does not publish images or deploy externally. Hosted runs require available Docker resources and access to the model host. Local workflow syntax was checked with actionlint.

For production, isolate migrations, replace root object storage access and local SMTP, restrict network ingress, terminate TLS, rotate secrets, provide external STOMP coordination before scaling, set resource budgets and alert ownership, and verify restoration in staging. Use reviewed image digests, a release approval gate and backward-compatible database changes. Roll back to a compatible application image or restore the coordinated snapshot in isolation. Do not delete migration rows to roll back.
