# Phase 5 · RabbitMQ and background processing

**Completed locally, 24 December 2026.** The eight-service development stack runs on Docker Desktop. No changes to claims or handover, no external deployment or Git commit.

**English.** Reports save first. A worker picks up the work, requests model predictions and sends results back to Spring. You can follow progress on the comparison page and retry a failed job.

**Hinglish.** Report save hote hi job bhi database mein save ho jata hai. Worker baad mein model se embeddings leta hai. Agar report edit ho gayi, toh purana result apply nahi hota.

## Acceptance checklist

| Requirement | Evidence |
|---|---|
| RabbitMQ Docker service, durable routing and persistent work | Pass. The pending processing request kept its event ID across a broker and worker restart. |
| Python worker and Spring result consumer | Pass. Two users' reports reached the comparison UI with real image similarity, ranked results and explanations. The worker calls the existing cached ML service. |
| Transactional outbox, retries and dead letters | Pass. Flyway V5 installed. The recovery suite interrupted MinIO and observed a successful retry. Inference failed four times, reached FAILED and generated a dead letter. A fresh job succeeded after ML returned. |
| Invalid payloads | Pass. Malformed requests and results reached the dead-letter queue. |
| Idempotency, stale work and manual recovery | Pass. MatchingIT repeated the same delivery at the application boundary, edited the report before a late result, exercised retry exhaustion and verified a new generation. Worker tests checked confirmation before acknowledgement and lost-confirm handling. |
| Job monitoring | Pass. Owner responses include state, attempt, correlation, timestamps and failure reason. UI shows queued, processing, retry and failed states. Queue depth and SQL commands are in the runbook. |
| Build and regression | Pass. Java 13 including real database and model integration, Vitest 7, Python worker 3, regular Edge Playwright 5, recovery Playwright 1. TypeScript, Vite and Compose builds passed. The FastAPI image and its test layer were reused. |
| Smoke and persistence | Pass. The eight services returned healthy. PostgreSQL retained migration history through V5 after restart. |
| Unverified | Multi-host failover, production hardening, sustained load, a process kill exactly between SQL commit and acknowledgement, and labelled model quality. |

The first recovery test correctly observed a dead-lettered inference failure but expected two transient malformed fixtures to survive a broker restart. Setting delivery mode 2 for those fixtures and waiting for routing fixed the test. The final test uses real service interruptions. The local dead-letter queue retains four test messages for inspection. Both work queues had zero waiting and zero unacknowledged messages with one consumer each. The protected worker input route returned 401 without credentials. All test reports were archived, with eight withdrawn and nine closed.

## Architecture and files

* Added backend/src/main/resources/db/migration/V5__processing_outbox.sql. The current processing job doubles as the transactional outbox. Report changes enqueue or cancel it inside PostgreSQL. V1–V4 were preserved.
* Added JobMessaging.java, ProcessingJobs.java and WorkerInputController.java under backend/src/main/java/com/lostlink/matching. Changed MatchService, MatchController, MatchStore, EmbeddingClient, auth/SecurityConfig, application.yml, backend/pom.xml and MatchingIT. Spring Boot manages spring-boot-starter-amqp.
* Added worker/Dockerfile, .dockerignore, worker.py and test_worker.py. Python 3.11 with Pika 1.3.2 handles one delivery at a time. Added rabbitmq:4.2-management and a lightweight worker to docker-compose.yml. Added credentials and ports to .env.example and generated missing local values with setup.ps1. Updated scripts/smoke.ps1.
* Changed frontend/src/reports/Matches.tsx and frontend/e2e/reports.spec.ts for asynchronous feedback and recovery tests. No new frontend dependency.
* Added [messaging guide](RABBITMQ.md), [decision 006](decisions/006-messaging.md) and this report. Updated README, AGENTS, PROJECT_STATUS, CHANGELOG and the architecture, storage, API, security, matching, Docker, testing, roadmap and interview guides.

[API details](API_REFERENCE.md) cover the protected internal GET /internal/jobs/{eventId}, job metadata on GET /api/v1/items/{id}/matches and 202 on POST /api/v1/items/{id}/matches/refresh. The [sequence diagram and operator guide](RABBITMQ.md) explain routing keys, lease expiry, failure classification, retry delays and stale events.

## Run and test

Use PowerShell from the repository root. Setup preserves existing values. Wait for [model health](http://localhost:8000/health) to show two ready models before the real inference tests.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:8000/health
```

Use Java 21, Node and Edge for host tests. The smoke check briefly restarts PostgreSQL. The last test deliberately interrupts the local broker, worker, MinIO and ML service. Run it on the isolated development project only.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
docker compose exec -T worker python -m unittest
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test --workers=1
$env:LOSTLINK_RECOVERY='1'
try { npx.cmd playwright test reports.spec.ts -g 'broker and worker' --workers=1 }
finally { Remove-Item Env:LOSTLINK_RECOVERY; Pop-Location }
docker compose up -d --wait
```

[App](http://localhost:3000) · [Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring](http://localhost:8080/actuator/health) · [FastAPI](http://localhost:8000/health) · [Mailpit](http://localhost:8025) · [RabbitMQ](http://localhost:15672) · AMQP 5672 · PostgreSQL 55432 · MinIO 9000/9001 · SMTP 1025. The worker has no host port.

Use two verified test members in separate browser profiles. Publish complementary reports. Open My reports → View potential matches. Follow the job through the comparison page or GET response. Refresh and check for 202, then DONE. Edit one report and verify a new version and correlation ID. Close the counterpart and check that its suggestion disappears. See the [monitoring commands](RABBITMQ.md).

## Limits and next step

A single broker and a single backend are intended for local use. Retry delays are 3, 6 and 12 seconds for processing failures. Broker failures retry separately. A lost lease can delay delivery for five minutes. The current job replaces prior generations. Dead letters require operator review. Shared broker credentials and local HTTP need production hardening. Notifications are planned later.

[Seven interview questions, model answers and exercise](INTERVIEW_PREPARATION.md) cover outbox atomicity, AMQP confirms, idempotency, locks, retry scheduling, prefetch and scaling.

**Next phase** is Phase 6, private claims, concurrent approval protection and verified handover.
