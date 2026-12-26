# Phase 8 · Organizations and administration

**Complete for local development · 26 December 2026.** All eight services healthy after restart.

## Acceptance checklist

| Scope | Result |
|---|---|
| Registration and approval | Passed. Mobile registration, pending access denied, ordinary user blocked from administration, platform approval through MockMvc with a real login and PostgreSQL. |
| Membership and isolation | Passed. Pending and removed members denied. Staff cannot create desks. Cross-team desk, report and policy actions rejected. |
| Inventory and organization dashboard | Passed. Edge at 390 px created a desk, changed consent, requested transfer, received and released a found item, searched by organization and closed it. PostgreSQL tests verified stale versions and custody history. |
| Cross-organization matching | Passed. Real model integration exercised stored recommendations in both directions. Withdrawal hides the pair on the next read. |
| Admin dashboard, moderation and analytics | Passed in component and backend tests. Overview and all queues returned successfully. Tested category addition, flag review, closure, competing claim rejection, disputed reservation release, account suspension and audit writes. |
| Builds and regression | Passed. Maven 31 with zero skipped, Vitest 8, Edge Playwright 8 in 3.5 minutes. TypeScript, Vite, both affected Docker builds, Compose configuration and live OpenAPI passed. |
| Persistence | Passed. V8 succeeded. One team, six audit events and two desk events survived a PostgreSQL restart. Both extensions and the original V1 record were verified. Zero active test reports and zero platform admin grants remained. |
| Failed | No unresolved failures in the executed checks. |
| Unverified | Live privileged admin browser session, production deployment, load, disaster recovery and multi-instance delivery. Python code was unchanged and its standalone suite was not rerun. |



**English.** A verified member can send a found item to an approved collection desk. Staff track physical custody. The finder verifies ownership after release. A public report can appear in Explore even when two organizations have disabled recommendations between them.

**Hinglish.** Finder apni report se collection desk choose karta hai. Staff item receive aur release record karte hain. Proof private rehta hai. Do alag organizations ke beech recommendation tabhi aati hai jab dono sharing on karein.

## What changed

* Added backend/src/main/java/com/lostlink/organization/{OrganizationController,OrganizationService}.java and admin/{AdminController,AdminService,Operations}.java. Updated auth/IdentityService, claim/{ClaimService,ClaimQueries}, item/{ReportService,ReportQueries,Reports}, matching/MatchStore and notification/NotificationWorker.
* Added backend/src/main/resources/db/migration/V8__organizations.sql. V1–V7 remain unchanged. New tables are organizations, organization_members, collection_desks and audit_events. Reports carry a scoped desk and intake state. Custody events reference desks. Claims track qualifying recommendation evidence and conversation reports track review. Function matching_allowed implements the bilateral consent rule.
* Added frontend/src/reports/Admin.test.tsx and backend tests OrganizationIT and AdminIT. Updated IdentityIT, ReportsIT, ClaimIT, MatchingIT, frontend/e2e/reports.spec.ts and scripts/smoke.ps1.
* Added frontend/src/reports/{Organizations,Operations,Admin}.tsx and operations.css. Updated frontend/src/AccountRoutes.tsx and reports/{Workspace.tsx,Details.tsx,data.ts}.
* Added this report, [permissions, analytics and manual tests](ORGANIZATIONS.md) and [decision 009](decisions/009-organizations.md). Updated AGENTS.md, README.md, CHANGELOG.md, PROJECT_STATUS.md, architecture, API, database, security, testing and interview guides.
* Rebuilt backend and frontend images. No new services, external providers, libraries, ports or secrets. One Spring application owns authorization, transactions and audit writes. The ML and worker code was unchanged.

## Run and test

Use PowerShell from the project root with Docker Desktop. The local build script stages the two changed services to avoid OneDrive reparse points and assumes existing infrastructure images. See [Docker setup](DOCKER_SETUP.md) for first installation.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-local.ps1
docker compose up -d --no-build --wait
docker compose ps
```

Wait for both models. Use Java 21, Node and Edge. The local desk fixture temporarily approves its own random organization via SQL, then suspends it. MockMvc checks the real approval API separately. Omit DESK_FIXTURE to stop the desk scenario at pending approval. The restart check briefly interrupts this project's database.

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
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
docker compose ps
```

[Organizations](http://localhost:3000/organizations) · [Admin](http://localhost:3000/admin) · [Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring](http://localhost:8080/actuator/health) · [FastAPI](http://localhost:8000/health) · [Mailpit](http://localhost:8025) · [RabbitMQ](http://localhost:15672) · PostgreSQL 55432 · MinIO 9000/9001 · SMTP 1025 · AMQP 5672.

Follow the [six-step walkthrough, endpoint table and metric formulas](ORGANIZATIONS.md). Study tenant-scoped authorization, composite foreign keys, row locks, optimistic versions, transaction boundaries and denominator selection. [Seven interview answers and an exercise](INTERVIEW_PREPARATION.md) cover these topics.

## Boundaries

Manual operator approval is required. No privileged account was seeded. Team roles are per membership. Staff return items to finders before claimant handover. Category management supports additions only. Public search is independent of cross-team recommendation consent. Refresh matching after enabling sharing for previously excluded pairs. Organization lists and rosters are currently unpaginated. Application-level audit immutability relies on restricted database grants. Test accounts and history are fictional and retained locally.

Next after authorization is Phase 9, performance optimization and advanced ML. No Phase 9 work, Git commit, push or deployment.
