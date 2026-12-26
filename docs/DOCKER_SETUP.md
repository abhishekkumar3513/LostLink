# Local operation

## Phase 10 · Monitoring profile

Re-run setup.ps1 before Compose, including on existing installations. For a synced Phase 9 checkout use the following.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
powershell -NoProfile -ExecutionPolicy Bypass -Command "& ./scripts/build-local.ps1 -Services backend,worker,frontend"
docker compose up -d --no-build --wait
docker compose --profile monitoring up -d --wait prometheus grafana
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/monitoring.ps1
```

Read [Deployment](DEPLOYMENT.md) for storage, variables and local operations.

## Phase 9 · Nine services

Run scripts/setup.ps1 to add the Redis password before using Compose. Redis 7 Alpine uses loopback REDIS_PORT (6379), no persistence and a 64 MB memory policy. Start all services with docker compose up -d --wait after builds. The backend can serve SQL reads through a Redis outage. The complete smoke test also requires authenticated PONG. See [Redis](REDIS.md) and [offline training](ML_TRAINING.md).

## Plain-file build option for OneDrive

Docker Desktop rejected a synced source file with “invalid file request” during Phase 7. On this machine run the commands below in PowerShell from the root. The last two steps rebuild Spring and React on an existing stack. On a new machine also build the other four local images using the optional line.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
# For a fresh build of every project image
powershell -NoProfile -ExecutionPolicy Bypass -Command "& ./scripts/build-local.ps1 -Services backend,frontend,ml,worker,postgres,minio"
# For only backend and frontend
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-local.ps1
docker compose up -d --no-build --wait
docker compose ps
```

The script writes ordinary copies of the selected build inputs into a new lostlink-build-* directory under the Windows temporary directory. It passes the original .env by path and leaves the temporary source copy available for inspection. The root Compose configuration still owns the volumes and startup. The WebSocket handshake uses /ws on the same host and port as the browser. Default allowed origins are localhost and 127.0.0.1 on WEB_PORT. Use the Compose frontend for acceptance tests.

Phase 6 uses the existing eight services. Run scripts/setup.ps1 as shown in README before rebuilding. HANDOVER_SECRET is generated locally and used by Spring for code verification and request fingerprints. Preserve it across restarts. Use only fictional handover codes in Mailpit.

Start with [the README](../README.md). Docker Compose project lostlink creates its default network and persistent pgdata volume. Keep the project name stable. Java connects through DB_URL and ML_URL using Compose DNS. The three app processes run without root privileges. Browser calls use relative paths. BuildKit reuses Maven and npm caches.

## Broker and worker

Run setup.ps1 for RABBIT_PASSWORD and WORKER_SECRET. Preserve lostlink_rabbitdata and use [the broker runbook](RABBITMQ.md). The worker depends on healthy RabbitMQ and Spring services at startup. Its health check reads the local consumer heartbeat. Check inference readiness separately.

## Model startup

Run setup.ps1 after upgrading for the shared ML_SECRET. Check [model readiness](http://127.0.0.1:8000/health) separately from container health. Keep the lostlink_models volume. See [weights and settings](AI_MATCHING_ENGINE.md). With the stack running, inspect the cache and retry startup after fixing network or disk issues.

```powershell
docker compose logs --tail 30 ml
docker compose exec -T ml python cache_models.py
docker compose restart ml
Invoke-RestMethod http://localhost:8000/health
```

## Port and startup troubleshooting

```powershell
Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -in 3000,8080,8000,55432,8025,1025,9000,9001,5672,15672 }
docker version
docker compose config -q
docker compose ps -a
docker compose logs --tail 80 postgres backend ml frontend minio mailpit rabbit worker
```

If a host port is busy, edit its value in .env and repeat docker compose up -d --build. Avoid printing expanded Compose secrets. Use the Linux engine. For registry failures check connectivity, then retry. For a database login failure restore the matching .env securely. Never reset a volume to repair configuration. If migration checksums differ, restore the original migration and make a new version. Treat missing extension binaries as an image issue. For 502 responses inspect backend health and Nginx logs. Check that local ports and the DNS names inside Compose are distinct.

## Photo storage

The MinIO Dockerfile compiles the [October security release](https://github.com/minio/minio/releases/tag/RELEASE.2025-10-15T17-29-55Z) inside Docker. The first build downloads source dependencies. Subsequent builds reuse BuildKit caches. The backend creates lostlink-private if absent. Start MinIO before Java. The console uses MINIO_USER and MINIO_PASSWORD from the ignored .env. Keep it on loopback. Back up photos together with the database.

## Hybrid development

For frontend development keep the full backend and worker stack in Compose. The worker resolves Spring and ML over Compose DNS. Use Node 24 and default ports. Start from the root.

```powershell
docker compose up -d --build --wait
Set-Location frontend
$env:API_ORIGIN='http://127.0.0.1:8080'
npm.cmd ci
npm.cmd run dev -- --port 5173 --strictPort
```

Use the Vite URL printed in the terminal. Stop local servers with Ctrl+C and close the terminal containing process credentials. Return to Compose from the root. The hybrid instructions are a development option. Acceptance uses Docker.
