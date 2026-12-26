# Phase 11 · Portfolio and interview preparation

**Complete locally · 26 December 2026.** This closes the authorized roadmap. The [README](../README.md) leads to a reproducible recovery demonstration, engineering walkthrough, performance evidence and interview materials.

## Acceptance and verification

| Check | Result |
|---|---|
| README, architecture, database and request flow | Passed locally. Mermaid sources and [walkthrough](PROJECT_OVERVIEW.md) follow the current services and V9 schema. Hosted rendering unverified. |
| Screenshots and demo | Passed. One extra Edge run of the claim scenario captured four reviewed images using fictional uploads and real inference. The comparison scored 89%. An incorrect code preceded successful handover. The competitor was rejected. |
| Benchmark and ML evidence | Passed by reviewing [local measurements](PERFORMANCE.md) and [recorded simulated results](benchmarks/phase9-synthetic.json). Experiments from Phases 9–10 were reused. |
| Resume, pitches, questions and challenges | Passed. [Resume](RESUME.md), [19 questions and rehearsal scripts](INTERVIEW_GUIDE.md) and [phase notes](INTERVIEW_PREPARATION.md). |
| Runtime | Passed Compose configuration, 11 healthy containers, two ready encoders, smoke and protected monitoring checks. |
| Regression | Passed 37 Maven, 8 Vitest and 11 Edge tests. Lint and TypeScript/Vite build passed. The gallery reruns one existing case and does not increase the 56 distinct tests. |
| Failures and limits | Initial Java and browser runs failed while Docker Desktop was offline. Smoke found zero loaded models during restart. Restarting Desktop and allowing model warmup resolved these failures. No outstanding failed checks in scope. |
| Outside this run | Python suites, disruptive recovery, database restart, clean image rebuild, JMeter and offline training were not repeated. Hosted CI, deployment, production throughput and real-world ranking quality remain unverified. |

## Implementation inventory

- Created docs/DEMO.md, PROJECT_OVERVIEW.md, RESUME.md, INTERVIEW_GUIDE.md, PHASE_11.md and decisions/012-portfolio.md under docs, plus docs/screenshots/home.png, comparison.png, notification.png and custody.png.
- Added frontend/e2e/portfolio.ts and modified frontend/e2e/reports.spec.ts. Capture is opt-in. [Decision 012](decisions/012-portfolio.md) explains the fixture and privacy trade-offs.
- Updated README.md, AGENTS.md, PROJECT_STATUS.md, CHANGELOG.md and the documents ARCHITECTURE.md, DATABASE_DESIGN.md, DEVELOPMENT_ROADMAP.md, CLAIMS_AND_RECOVERY.md and INTERVIEW_PREPARATION.md in docs.
- No API, dependency, Docker service, runtime policy or migration changes. Flyway remains at V9. No commit, push, image publication or deployment.

## Reproduce in Windows PowerShell

Run from the root with Docker Desktop, Java 21, Node and Edge. Testcontainers needs Docker and the local lostlink-postgres:16 image. Use [the build fallback](DOCKER_SETUP.md) if OneDrive blocks context transfer.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose --profile monitoring config -q
docker compose up -d --build --wait
docker compose --profile monitoring up -d --wait prometheus grafana
docker compose --profile monitoring ps
Invoke-RestMethod http://localhost:3000/api/v1/status
```

Wait for modelsLoaded to equal 2 and inference to read ready. Allow two scrapes before checking monitoring. Use a local development stack because the tests create records and send fictional email to Mailpit.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/monitoring.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Set-Location frontend
npm.cmd ci
npm.cmd run lint
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
$env:DESK_FIXTURE='1'
npx.cmd playwright test --workers=1
$env:PORTFOLIO_CAPTURE='1'
npx.cmd playwright test --workers=1 -g 'private claim, proof'
Remove-Item Env:PORTFOLIO_CAPTURE,Env:DESK_FIXTURE
Set-Location ..
```

Visit [the app](http://localhost:3000), [Swagger](http://localhost:3000/swagger-ui/index.html), [Mailpit](http://localhost:8025), [Spring](http://localhost:8080/actuator/health) and [FastAPI](http://localhost:8000/health). Default host ports include PostgreSQL 55432, Redis 6379, SMTP 1025, MinIO 9000/9001 and RabbitMQ 5672/15672. Protected [Prometheus](http://localhost:9090/targets) and [Grafana](http://localhost:3001/d/lostlink-ops) use the optional monitoring profile.

**Manual rehearsal** — Follow the [demo](DEMO.md) with two isolated profiles. Check visibility before approval and after reservation, then compare both recovery histories. Keep mail, proof and codes off screen. When finished, use `docker compose --profile monitoring stop` to preserve volumes.

## What to learn

**English** — A plausible match starts a conversation. A verified handover finishes it.

**Hinglish** — Match milne se sirf ek clue milta hai. Private proof aur handover verify hone ke baad hi return complete hota hai.

Practice [questions 5, 9, 12, 14 and 15 with answers](INTERVIEW_GUIDE.md#practice-questions) on partial uniqueness, vector similarity, readiness, the outbox and redelivery. Complete the [race exercise](INTERVIEW_GUIDE.md#exercise) and explain why each state change is safe. The recommended next step is a timed rehearsal. No additional phase is scheduled.
