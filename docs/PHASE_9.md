# Phase 9 · Performance optimization and advanced ML

**Complete for local development · 26 December 2026.** Nine Docker services are healthy after a PostgreSQL restart. Measured results favor retaining the existing live ranker and exact vector search. No Phase 10 implementation, commit, push or deployment.

**English.** You can look for items along the path you traveled without saving that route. You can tell LostLink whether a recommendation looks correct. Returning an item still requires separate verification.

**Hinglish.** Apne approximate stops daal kar raaste ke aas-paas items dhoondh sakte ho. Route save nahi hota. Feedback se ranking ko evaluate karte hain. Item return karne ke liye ownership verification abhi bhi zaroori hai.

## Acceptance checklist

| Requirement | Result |
|---|---|
| Redis and invalidation | Passed. Authenticated PONG, unauthenticated rejection, real TTL and hit tests, rollback preservation, eviction on commit, simulated failure fallback and identical cached and direct bodies. Redis avoided SQL reads but was slower for 16 categories. |
| Database and query changes | Passed. Flyway V9 active feed indexes and inlinable matching eligibility query applied. Both extensions and all nine migrations passed smoke checks. |
| Spatial and vector retrieval | Passed. Temporary 10,000-row synthetic benchmark rolled back. GiST returned the same 23 hits. HNSW achieved 79.67% neighbor recall at 10 with no batch speed advantage. [Plans and timing interpretation](PERFORMANCE.md). |
| Private routes | Passed. Browser searched between two waypoints at 390 px, checked no-store, unchanged URL and form clearing. Java tested segment distance, type filter, suspended owners and collapsed routes. |
| Labels | Passed. Tested current owner, retry, conflicting votes, stale revisions and linked recovery. Export verified on two fictional candidates. One vote, one claim snapshot and two training candidates survived PostgreSQL restart. Zero active test reports remained. |
| Supervised ranking | Passed on synthetic inputs. Trained and reloaded two estimators, evaluated five methods on 116 held-out objects, wrote confusion matrices and precision-recall curves. [Results](ML_TRAINING.md). |
| Regression | Maven 35, Vitest 8, Edge 8 and Python 3 ranking tests passed. Docker builds for backend and frontend, TypeScript, Vite, Compose, OpenAPI, connectivity, PostgreSQL restart and smoke checks passed. |
| Failed | No unresolved failures in executed tests. Latency improvements from Redis and HNSW were not demonstrated. |
| Unverified | Real labeled photo ranking, full production distribution, sustained loads, full live Redis outage, large reviewed training input, distributed deployments. The unchanged encoder suite was not rerun separately. |

## Implementation inventory

* New backend/src/main/resources/db/migration/V9__retrieval_feedback.sql, item/CategoryCache.java and item/CategoryCacheIT.java under the matching Java source and test roots. Updated backend/pom.xml, application.yml, admin/AdminService, item/{ReportController,ReportQueries,Reports}, matching/{MatchController,MatchService,MatchStore}, ReportsIT and MatchingIT. V1–V8 unchanged.
* New frontend/src/reports/RouteSearch.tsx. Updated Workspace.tsx, Matches.tsx, Admin.tsx and frontend/e2e/reports.spec.ts.
* Added ml-service/ranking/{train.py,test_training.py,requirements.txt}, scripts/{retrieval.sql,train.ps1,export-feedback.ps1}. Updated docker-compose.yml, .env.example, ignored .env, scripts/identity-tests.ps1 and scripts/smoke.ps1.
* Added this report, REDIS.md, ML_TRAINING.md, PERFORMANCE.md, benchmarks/phase9-synthetic.json and decisions/010-performance.md. Updated README, AGENTS, PROJECT_STATUS, CHANGELOG and architecture, database, API, Docker, matching, security, testing, roadmap and interview guides.
* Added Spring Boot Data Redis and its managed Lettuce client. Redis 7 Alpine is disposable. Reused the ML image's scikit-learn 1.9.1, joblib 1.6.0, SciPy 1.17.1 and NumPy 2.2.6 for offline fitting. No new model downloads. Trained artifacts stay in ignored .local/ranking/synthetic.
* POST /api/v1/search/route and POST /api/v1/items/{id}/matches/{candidate}/feedback are new. Admin overview adds cache counters. [Payloads](API_REFERENCE.md) · [architecture decision](decisions/010-performance.md) · [cache policy](REDIS.md).

## Run in PowerShell

From the repository root with Docker Desktop. The OneDrive staging script rebuilds the changed applications using existing infrastructure images. See [Docker setup](DOCKER_SETUP.md) for a new installation.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-local.ps1
docker compose up -d --no-build --wait
docker compose ps
```

Wait for both encoders to load. Use Java 21, Node and Edge. The fixture temporarily approves its own fictional organization through local SQL and leaves it suspended. The restart test briefly interrupts this project's PostgreSQL service.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
$env:DESK_FIXTURE='1'
npx.cmd playwright test --workers=1
Pop-Location
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/train.ps1
Get-Content scripts/retrieval.sql | docker compose exec -T postgres psql -X -U postgres -d lostlink -v ON_ERROR_STOP=1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
```

## Manual checks and learning

1. Open [Explore](http://localhost:3000/explore) with a verified fictional account. Publish a found report around 12.97, 77.59. Choose Search along a route, use stops 12.97, 77.49 and 12.97, 77.69 and a 1 km corridor. Clear it. Check that no stops appear in the URL.
2. From another account publish a similar lost report. Open Potential matches, review the evidence and select Same item or Different item. Correcting a vote should leave one vote. See [review preparation](ML_TRAINING.md).
3. Reopen Explore and inspect [administrator](http://localhost:3000/admin) catalog counters with an authorized account. Check the [API schema](http://localhost:3000/swagger-ui/index.html), [Spring](http://localhost:8080/actuator/health), [ML](http://localhost:8000/health), [Mailpit](http://localhost:8025) and [RabbitMQ](http://localhost:15672). Local ports are PostgreSQL 55432, Redis 6379, MinIO 9000/9001, SMTP 1025 and AMQP 5672.
4. Study cache-aside invalidation, exact versus approximate neighbors, GiST, physical-object splits, imbalance and ranking metrics. [Eight interview questions with answers and exercise](INTERVIEW_PREPARATION.md).

Next after authorization is Phase 10, testing, DevOps and monitoring.
