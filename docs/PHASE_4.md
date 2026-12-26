# Phase 4 · AI/ML matching engine

**Complete for local CPU use, 24 December 2026.** Six healthy services. No Phase 5 infrastructure, deployment, commit or push.

**English.** Two members can compare a lost item and a found item. A score and reasons help decide which report to investigate. Only public report information participates.

**Hinglish.** Lost aur found reports ki photos, description, jagah, time aur details compare hoti hain. Similarity se suggestion milta hai. Ownership ka proof alag chahiye.

## Acceptance checklist

| Check | Result and evidence |
|---|---|
| Model setup, caching and restart | Pass. Both pinned weight files passed SHA-256 checks. FastAPI returned two ready models after restart. |
| Image and text embeddings | Pass. A real CPU probe before V4 measured 512 image and 384 text dimensions and norms within 0.000001 of one. Repeated photos, different colours and unrelated text were checked. |
| pgvector and persistence | Pass. V1–V4 succeeded. MatchingIT used PostgreSQL and the actual encoder. Browser reads retrieved stored results in both directions. |
| Candidate selection and scoring | Pass. Exact text and photo distances, geographic proximity, category, time, missing data, normalized attributes and configurable weights. A text-only exact pair outranked a weaker candidate. |
| Authorization and freshness | Pass. Tests covered same-owner exclusion, suspension, non-owner 403, edit invalidation, closure, private note exclusion and regeneration. |
| Explanations and side-by-side UI | Pass. Edge loaded both photos and reasons, checked mobile bounds at 390 px and captured a 1366 px desktop comparison. The generated backpack fixture scored 98% in one run. That result says nothing about general accuracy. |
| Build and tests | Pass. Maven 12 including integration tests, Vitest 7, Pytest 3, standalone real model probe, Playwright 5. TypeScript, Vite, Compose build, smoke and PostgreSQL restart passed. Both owner operations appeared in OpenAPI. |
| Outside this phase | Unverified GPU, production throughput, HNSW trade-offs, ranking quality on labelled data, multi-instance recovery and full backup restoration. No outstanding failed Phase 4 checks. |

## Changes and decisions

* New Java files under backend/src/main/java/com/lostlink/matching are EmbeddingClient, MatchController, MatchService, MatchStore, Ranker and RankingPolicy. Added EmbeddingClientTest, RankerTest and MatchingIT under the corresponding test package. Modified ReportQueries, PhotoStore, Connectivity and application.yml.
* Added backend/src/main/resources/db/migration/V4__matching.sql with report_embeddings, image_embeddings, match_results, lookup indexes and transactional invalidation. V1–V3 remain unchanged. See [database](DATABASE_DESIGN.md).
* Added ml-service/cache_models.py, encoders.py and test_encoders.py. Modified main.py, test_health.py, requirements.txt and Dockerfile. New CPU stack includes torch 2.10.0, torchvision 0.25.0, OpenCLIP 3.2.0, Sentence Transformers 5.2.3, Transformers 4.57.6, NumPy 2.2.6, Pillow 12.2.0 and safetensors 0.7.0. No new Java or browser library required.
* Added frontend/src/reports/Matches.tsx, Matches.test.tsx and matches.css. Modified Workspace.tsx, Details.tsx, App.tsx, session.ts and the reports and status Playwright suites.
* Updated docker-compose.yml, .env.example, ignored .env, scripts/identity-tests.ps1 and scripts/smoke.ps1. No new service. ML gained a persistent cache and resource limits. Spring gained matching configuration. Nginx serves the rebuilt UI.
* Added this report, [engine guide](AI_MATCHING_ENGINE.md) and [decision 005](decisions/005-matching.md). Updated README, AGENTS, CHANGELOG, PROJECT_STATUS and the architecture, roadmap, database, HTTP, Docker, testing, security and interview guides.

Java owns permissions and transactions. Python supplies normalized vectors. A single-instance scheduled scan processes pending reports after publication. Exact retrieval and capped reranking provide a baseline. [Technical flow, formula, configuration and costs](AI_MATCHING_ENGINE.md).

[HTTP contract](API_REFERENCE.md) covers GET /api/v1/items/{id}/matches, POST /api/v1/items/{id}/matches/refresh and internal POST /internal/embed. Health now reports inference state. No access to a private note or profile image is needed.

## Run and verify in PowerShell

Run at the repository root using Docker Desktop. Wait for the last command to report ready and two models. The model cache persists separately from PostgreSQL and MinIO.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:8000/health
```

The following checks require Java 21, Node, Edge and the default enabled model configuration. The restart briefly interrupts this project's database. The independent encoder probe loads another copy of the models. Docker runs Pytest in the ML build stage.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Get-Content -Raw ml-service/test_encoders.py | docker compose run --no-deps --rm -T ml python -
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test --workers=1
Pop-Location
```

[Frontend](http://localhost:3000) · [Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring](http://localhost:8080/actuator/health) · [FastAPI](http://localhost:8000/health) · [Mailpit](http://localhost:8025) · PostgreSQL 55432 · MinIO 9000/9001 · SMTP 1025.

Use two separate browser profiles and fictional accounts verified via Mailpit. Publish a lost navy backpack and a similar found backpack near the same landmark. Open My reports → active item → View potential matches. Check both photos, reasons and component weights. Refresh, remove the found photo and check that its weight is redistributed after indexing. Close the found report. Reload the lost comparison and confirm the suggestion is gone.

## Troubleshooting and learning

The first runtime probe imported a test-only dependency. Moving that import inside the unit test fixed it. A PyTorch user lookup also required a named non-root Linux account. Both problems were fixed before generating the schema. Build warnings about Mockito agent loading and bundler annotations were nonblocking. The final local database had 27 fictional accounts, 5 withdrawn and 7 closed reports with no active fixtures.

A missing or corrupt object can leave an item pending. Expensive manual refreshes serialize on this JVM. Exact vector scans still grow with the eligible collection. Keep local development ports private. [Seven interview questions with answers and an exercise](INTERVIEW_PREPARATION.md) cover cosine, missing signals, database locks, retrieval, CPU memory, timeouts and evaluation.

**Recommended next phase** is Phase 5, RabbitMQ with transactional outbox, version checks, idempotency and retry handling.
