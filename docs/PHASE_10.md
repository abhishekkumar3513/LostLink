# Phase 10 · Testing, DevOps and monitoring

**Complete for local development · 26 December 2026.** All nine application containers and both optional monitoring containers were healthy after verification. No new database migration. V1–V9 are unchanged. No deployment, commit, image publication, push or Phase 11 work.

**English.** The tests follow an item from reporting to confirmed return. Monitoring shows how long requests take and where background work is waiting. A fresh database test catches setup mistakes that a previously initialized machine could miss.

**Hinglish.** Ab tests report se verified return tak poora flow check karte hain. Grafana par API ka response time, pending queue aur failed jobs dikhte hain. Fresh database test se pata chalta hai ki nayi machine par migrations sahi chalengi ya nahi.

## Acceptance and measured results

| Check | Evidence |
|---|---|
| Java | Passed 37, zero skipped. Includes real PostgreSQL, Redis, HTTP boundaries, rollback, idempotency, 100 competing claim decisions and Testcontainers applying all nine migrations twice with no pending work on the second run. |
| Frontend | Passed 8 Vitest tests, Biome selected lint rules, TypeScript and Vite. Production npm audit reported zero advisories at test time. |
| Browser | Passed 11 standard Edge cases and 1 separate failure-recovery case. Two members publish complementary items, real encoders produce vectors, and the claimant receives an explanation and match notification. The flow verifies proof access, review, approval, one-time return, rival rejection and custody history. |
| Responsive and accessibility | Passed keyboard skip-link navigation and axe WCAG 2.0/2.1 A and AA checks on home, login and registration at 360, 768 and 1440 px. Existing mobile flows also exercised reports, claims and desk inventory at 390 px. |
| Python | Passed 3 FastAPI and image tests in the ML test image, 3 worker tests in Docker and 3 ranking tests. Synthetic training and artifact round-trip completed again. |
| Recovery | Passed malformed event rejection, broker and worker restart with the same pending event, MinIO retry, inference retry exhaustion, dead lettering and manual refresh. Three operational queues had zero ready or unacknowledged messages and one consumer each. Seven processing dead letters remain for inspection, including prior test history. |
| Load | Passed Apache JMeter 5.6.3. Two users, six iterations each, 84 measured samples plus two warmups, zero errors. Measured interval 5.784 s. All 18 fictional pilot and final reports closed. [Conditions, sample times and limitations](PERFORMANCE.md). |
| Monitoring and Docker | Passed builds for backend, worker and frontend, private scrape denial, two healthy targets, Grafana source health and all 12 dashboard expressions returning series after traffic. Compose smoke and PostgreSQL restart passed with nine successful migrations and zero active reports. |
| Delivery | GitHub Actions workflow added and passed actionlint with ShellCheck after correcting an unused loop variable. Equivalent local components exercised. |
| Failed | No outstanding failures in the executed checks. |
| Unverified | Hosted Actions, paid or production deployment, full disaster restoration, manual screen-reader coverage, formal security assessment, sustained load and a 500-photo real-world labeled benchmark. |

**66 distinct automated cases** across Maven, Vitest, Playwright and Python. Repeat runs, JMeter samples, smoke probes and lint are excluded from that count.

## Implementation inventory

* Added .github/workflows/verify.yml, infrastructure/monitoring/prometheus.yml, provisioning/datasources/source.yml, provisioning/dashboards/provider.yml and dashboards/operations.json under the monitoring directory. Updated docker-compose.yml and .env.example. The ignored .env received generated credentials. New optional services are Prometheus v3.5.0 and Grafana 12.3.1, with promdata and grafdata volumes.
* Added backend operations/RequestLog.java, operations/BusinessMetrics.java and test operations/MigrationContainerIT.java under com.lostlink. Updated pom.xml, Dockerfile, application.yml, auth/SecurityConfig, matching/JobMessaging and MatchService, auth/IdentityIT and worker/worker.py. Dependencies include Micrometer Prometheus and Testcontainers. JVM processor count is bounded. The worker now returns optional inferenceMillis. GET /actuator/prometheus requires a separate secret. No new public business endpoint.
* Updated infrastructure/nginx/nginx.conf, frontend/Dockerfile, package.json, package-lock.json, src/App.tsx, src/style.css, src/reports/Workspace.tsx and e2e/reports.spec.ts. Added e2e/accessibility.spec.ts. Added Biome 2.3.11 and axe-core Playwright 4.11.0. Nginx applies response headers once, compresses CSS and JavaScript, and gives versioned assets long-lived expiry.
* Added performance/lostlink.jmx, performance/workload.groovy and scripts/{get-jmeter,load,monitoring}.ps1. Updated scripts/identity-tests.ps1 and train.ps1. JMeter and local results stay in .local.
* Added [deployment](DEPLOYMENT.md), [troubleshooting](TROUBLESHOOTING.md), [monitoring](MONITORING.md), this report and [decision 011](decisions/011-operations.md). Updated README, AGENTS, PROJECT_STATUS, CHANGELOG, architecture, Docker setup, development roadmap, interview notes, testing, performance and security guides.

## Reproduce in PowerShell

From the existing project root with Docker Desktop. For a first installation see [deployment](DEPLOYMENT.md). On this OneDrive machine use plain-file staging. Wait until both ML encoders are ready.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose --profile monitoring config -q
powershell -NoProfile -ExecutionPolicy Bypass -Command "& ./scripts/build-local.ps1 -Services backend,worker,frontend"
docker compose up -d --no-build --wait
docker compose --profile monitoring up -d --wait prometheus grafana
docker compose --profile monitoring ps
Invoke-RestMethod http://localhost:8000/health
```

Use Java 21, Node 24 and Edge. The desk fixture changes only its new fictional organization. The recovery scenario and restart smoke check interrupt this local stack. Run when idle.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/train.ps1
Push-Location frontend
npm.cmd ci
npm.cmd run lint
npm.cmd test
npm.cmd run build
npm.cmd audit --omit=dev
$env:BROWSER_CHANNEL='msedge'
$env:DESK_FIXTURE='1'
npx.cmd playwright test --workers=1
$env:LOSTLINK_RECOVERY='1'
npx.cmd playwright test --workers=1 -g 'broker and worker failure recovery'
Remove-Item Env:LOSTLINK_RECOVERY
Pop-Location
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/get-jmeter.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/load.ps1 -Users 2 -Rounds 6
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/monitoring.ps1
Get-Content -Raw .github/workflows/verify.yml | docker run --rm --network none -i rhysd/actionlint:1.7.7 -
```

The ML Docker test stage runs pytest during a fresh build. The worker Docker build runs unittest. For a standalone repeat on a plain filesystem use the following.

```powershell
docker build --target test -t lostlink-ml-test:local ml-service
docker run --rm lostlink-ml-test:local python -m pytest -q
docker compose run --rm --no-deps -T worker python -m unittest
```

## Manual verification and learning

Open [LostLink](http://localhost:3000), press Tab and Enter to skip navigation. Use two fictional profiles and [Mailpit](http://localhost:8025) to report and return a matching item. Compare its claim and custody history, then inspect [Prometheus targets](http://localhost:9090/targets) and [Grafana](http://localhost:3001/d/lostlink-ops) after two scrapes. Use admin and the local GRAFANA_PASSWORD for the initial Grafana login. The application admin role remains separate.

[Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring health](http://localhost:8080/actuator/health) · [ML health](http://localhost:8000/health) · [RabbitMQ](http://localhost:15672) · AMQP 5672 · SMTP 1025 · PostgreSQL 55432 · Redis 6379 · MinIO 9000/9001.

Review [security findings](SECURITY.md), request correlation, test isolation, percentile interpretation, queue semantics and [eight interview answers with an exercise](INTERVIEW_PREPARATION.md). Next after authorization is Phase 11, portfolio and interview preparation.
