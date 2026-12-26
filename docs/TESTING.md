# Verification runbook

## Phase 10

[Phase report](PHASE_10.md) lists exact commands and results. MigrationContainerIT requires Docker access and the built lostlink-postgres:16 image. It starts a disposable PostgreSQL instance, creates the runtime role, applies all migrations, verifies a second no-op migration and exercises vector and spatial operators. Existing service tests use the real Compose dependencies.

Playwright checks the member flow from two published reports through explanation and match notification to verified return, competing-claim rejection and custody history. The browser suite includes keyboard skip navigation, viewport bounds and automated axe WCAG 2.0/2.1 A and AA checks on home, login and registration at 360, 768 and 1440 pixels. These checks cover specific pages and states. Manual screen-reader and broad authenticated-page audits remain open.

The optional recovery test intentionally stops and restarts local project services. Run it separately on an idle development stack. It adds dead letters to the broker for inspection. Avoid running during normal use. [JMeter measurements](PERFORMANCE.md) use a fresh verified account on loopback.

## Phase 9

[Phase 9 commands and acceptance checks](PHASE_9.md) require local PostgreSQL, Redis, the current ML image and both ready encoders. CategoryCacheIT uses the project category key and the default positive TTL. scripts/retrieval.sql works inside an isolated transaction. Re-run scripts/train.ps1 to verify split isolation and serialization on synthetic data.

## Phase 8

[Commands and results](PHASE_8.md) cover real PostgreSQL, administrator checks and the optional local DESK_FIXTURE browser scenario. Run with just one browser worker. The fixture creates a random application, updates only its organization state through local Compose, and leaves the team suspended. Approval through Spring is tested separately inside a rolled-back transaction.

## Phase 7

Run setup.ps1 and start the stack. Use [staged builds](DOCKER_SETUP.md) on OneDrive. Wait for two ready models. Run scripts/identity-tests.ps1, then use the following targeted browser check or the full Playwright suite. Use only fictional data. The browser test leaves test chats, reports and alerts in the local database.

```powershell
Push-Location frontend
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test reports.spec.ts -g 'private conversation' --workers=1
Pop-Location
```

ChatIT covers replay, cursors, receipts, access denial, closed conversations, suspension and blocking. NotificationIT exercises real SQL transactions and substitutes mail and AMQP interfaces for deterministic failure and redelivery checks. The browser test uses the deployed stack, including Nginx, WebSocket, RabbitMQ and Mailpit. It validates authorized STOMP SEND and delivery, a forbidden subscription, unread messages, moderation reports, blocking, email toggles, reminders and duplicate prevention. CHAT_CAPTURE=1 saves a mobile screenshot in ignored .local.

## Phase 6

Run setup.ps1 for HANDOVER_SECRET, start the eight services and wait for model readiness. The Java suite includes ClaimIT. Unlike the earlier rollback-only fixtures, its race and explicit rollback cases require committed setup in independent transactions. They leave fictional test members, archived reports and their history. Use a development database. A barrier releases 100 virtual-thread decisions across two reviewed claims. The test requires one success, 99 state conflicts and exactly one reservation event.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Push-Location frontend
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test reports.spec.ts -g 'private claim' --workers=1
Pop-Location
```

The browser test creates three test accounts and a real ranked pair, uploads proof, checks private reads, reviews and approves the claim, reads the local Mailpit message, tests a wrong code and completes the return. It checks replay rejection, both report statuses, the rival decision and visible custody history. Set CLAIM_CAPTURE=1 for a local screenshot with fictional private details. Never share real evidence or tokens in logs or captures.

## Phase 5

Start all eight services. Docker builds execute worker unit tests. The Java suite uses MATCH_SCAN=false in its own process to avoid consuming deployed jobs. The normal Playwright suite runs real queued inference and checks HTTP 202 and DONE. The following extra test deliberately stops local services. Use only on this project's development stack, with no unrelated work in progress. It leaves a withdrawn test report, a fictional account and test dead letters.

```powershell
docker compose exec -T worker python -m unittest
Push-Location frontend
$env:BROWSER_CHANNEL='msedge'
$env:LOSTLINK_RECOVERY='1'
try { npx.cmd playwright test reports.spec.ts -g 'broker and worker' --workers=1 }
finally { Remove-Item Env:LOSTLINK_RECOVERY; Pop-Location }
docker compose up -d --wait
docker compose ps
```

See [recovery semantics](RABBITMQ.md). The test confirms invalid request and result rejection, restarts the broker and worker with a pending request, interrupts MinIO, stops inference until the retry limit and starts it again. After external interruption use docker compose up -d --wait from the root to restore services.

## Phase 4

Enable ML_ENABLED=true and wait for inference ready before Java, Playwright and model checks. The isolated probe loads a second CPU process. On a constrained machine run it before starting the main ml process once the model cache is populated.

```powershell
Invoke-RestMethod http://localhost:8000/health
Get-Content -Raw ml-service/test_encoders.py | docker compose run --no-deps --rm -T ml python -
```

MatchingIT uses real embeddings and PostgreSQL in a rollback transaction. The browser suite waits for the automatic scan, checks both owners, compares processed images, refreshes and closes the counterpart. Run against a development database with fictional reports and default scoring settings. See [results](PHASE_4.md).

For [Phase 3](PHASE_3.md) regression checks, run setup.ps1 using the README command and start the full stack before the Java suite. scripts/identity-tests.ps1 includes *Test and *IT classes. ReportsIT rolls back fixtures and tests pagination, radius and time filtering, privacy and media ID validation. Playwright reports.spec.ts uses fictional members, generated PNGs, browser navigation, MinIO and PostgreSQL. It leaves test users, messages and archived items. Set MINIO_ORIGIN if the object API differs from http://127.0.0.1:9000. Leave REPORT_CAPTURE unset for routine tests.

Run from the root with .env initialized. Normal builds include Maven tests, Vitest, TypeScript and a Pytest stage. Docker can reuse successful layers. Force execution and inspect results as follows.

```powershell
docker compose --progress plain build --no-cache backend frontend ml
docker compose up -d --wait
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
```

The smoke suite checks HTTP responses, OpenAPI operations, both PostgreSQL operators and successful Flyway V1–V6. The restart option compares the PostgreSQL process start time before and after, confirms the same V1 migration checksum and install time and rechecks both dependencies via Nginx. Backup restoration remains unverified.

## Individual checks

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Push-Location backend
.\mvnw.cmd test
Pop-Location
docker build --progress plain --target test -t lostlink-ml-test ml-service
docker run --rm lostlink-ml-test python -m pytest -q -p no:cacheprovider
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
npm.cmd audit
$env:BROWSER_CHANNEL='msedge'
$env:WEB_ORIGIN='http://localhost:3000'
$env:MAIL_ORIGIN='http://127.0.0.1:8025'
npx.cmd playwright test --workers=1
Pop-Location
```

Use a running stack for Playwright. Adjust WEB_ORIGIN when WEB_PORT changes. If Edge is unavailable, leave BROWSER_CHANNEL unset and run npx.cmd playwright install chromium in frontend first. MockMvc isolates SQL and HTTP errors, Vitest simulates partial and total outages, and Playwright exercises the deployed system without mocks.

```powershell
docker compose exec -T postgres psql -U postgres -d lostlink -c "SELECT extname,extversion FROM pg_extension ORDER BY 1"
docker compose exec -T postgres psql -U postgres -d lostlink -c "SELECT version,description,success FROM flyway_schema_history"
```

The identity script runs the Java unit tests plus IdentityIT against local PostgreSQL. The test transaction rolls back all temporary users and privileges. Playwright creates persistent randomized example.test accounts, tests mail links, concurrent rotation, replay revocation and sign-out. Mailpit search must be reachable through MAIL_ORIGIN. Runs within one minute can share the auth limit. See [the Phase 2 report](PHASE_2.md) for results. Run persistence checks when a brief local database interruption is acceptable.
