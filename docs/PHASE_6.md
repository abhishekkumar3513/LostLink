# Phase 6 · Claims and recovery

**Complete for local use on 24 December 2026.** The local workflow now covers finding a candidate, privately reviewing a claim, reserving the property and recording its return. No chat, notification workers, organization desks, public deployment, commit or push were added.

**English.** The finder compares private answers and proof before choosing a claimant. Only one person can have a reservation at a time. At collection a code confirms one return. Both participants can see its history.

**Hinglish.** Finder private details aur proof check karta hai. Ek item par ek hi claim reserve ho sakta hai. Collection ke waqt sahi code se return complete hota hai aur dono users history dekh sakte hain.

## Acceptance checklist

| Requirement | Result and evidence |
|---|---|
| Claim submission, private question and proof | Pass. A verified member followed a real match, submitted private answers and uploaded a generated receipt image. The finder saw the protected JPEG. Anonymous access returned 401, another member got 404 and summaries excluded answers. |
| Manual review, approval and rejection | Pass. The claimant could not approve. The finder reviewed and reserved the report. It disappeared from other members' report views. Competing claims closed on recovery. Java covered rejection, dispute, reopening and withdrawal. |
| Concurrent approvals | Pass. A barrier released 100 virtual-thread decisions across two reviewed claims using independent transactions. One approval, 99 conflicts, one reservation and one reservation event. |
| Transaction integrity | Pass. Explicit rollback after a successful code check restored the unused code, reservation and absence of a recovery and return event. Repeated requests returned their receipts. Changed payloads on the same key were rejected. |
| OTP verification | Pass. The browser read the local claimant email, observed resend throttling, submitted a wrong code, confirmed the correct code and saw a second return rejected. Java checked expiry and lockout after five distinct failures. |
| Recovery and custody | Pass. Both the found and unchanged linked lost report became RECOVERED. The claimant saw a recovery reference and one return in the mobile timeline. |
| Build and tests | Pass. Maven 19, Vitest 7, Playwright 6. TypeScript, Vite and Docker builds passed. Existing model and worker code was unchanged. |
| Persistence | Pass. V1–V6 succeeded. The project database retained both recoveries across restart. Four linked reports were RECOVERED, two RETURNED events existed and no active test reports remained. PostgreSQL denied the app role UPDATE on custody_events and DELETE on claim_history. All eight Compose services healthy. |
| Remaining unverified | External SMTP, multiple backend replicas, a sustained load benchmark, independent dispute arbitration, organization desk transfers and production evidence storage controls. |

The first race exposed a JDBC connection acquisition timeout. Five pool connections were occupied by contenders and other threads exceeded the two-second pool wait. ClaimService now admits three writes at a time per JVM with a fair semaphore and bounded wait before opening a transaction. SQL locks and indexes enforce correctness. The final race kept the same 100 simultaneous callers. This is a concurrency test, with no throughput or production capacity claim.

## Changes

* Created backend/src/main/java/com/lostlink/claim/{Claims,ClaimController,ClaimService,ClaimQueries,Handover}.java, backend/src/test/java/com/lostlink/claim/ClaimIT.java and backend/src/main/resources/db/migration/V6__claims_and_recovery.sql. Updated PhotoStore and SecurityConfig for proof lifecycle and Idempotency-Key.
* V6 adds claims, claim_history, custody_events, handover_codes, recoveries and claim_requests. The existing media_objects table supports one optional proof. Added RESERVED and RECOVERED report states and partial uniqueness constraints. Historical found reports received discovery and reporting events. Prior migrations remain unchanged.
* Added frontend/src/reports/Claims.tsx and claims.css. Updated session.ts, AccountRoutes.tsx, reports/Workspace.tsx, Details.tsx, Matches.tsx, data.ts and e2e/reports.spec.ts.
* Updated .env.example, ignored local .env, docker-compose.yml, scripts/identity-tests.ps1 and scripts/smoke.ps1. The Spring service receives HANDOVER_SECRET. No new service, host port or dependency. The handover controls follow the [OWASP OTP guidance](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html#one-time-passwords). Existing Java crypto, JDBC, Spring Mail, MinIO, React Query and Playwright were reused.
* Added [workflow](CLAIMS_AND_RECOVERY.md), [decision 007](decisions/007-claims.md) and this report. Updated README, AGENTS, PROJECT_STATUS, CHANGELOG and the architecture, low-level design, schema, API, security, Docker, testing, roadmap and interview notes.

[API contracts](API_REFERENCE.md) include POST /api/v1/items/{found}/claims, GET /api/v1/claims, GET /api/v1/claims/{id}, GET /api/v1/claims/{id}/proof and POST /api/v1/claims/{id}/actions. Use recovered=true on the list for completed claims. Actions share the same state checks, expected version and idempotency contract.

## Run and verify

From the repository root in Windows PowerShell with Docker Desktop running, wait for [inference readiness](http://localhost:8000/health) after startup.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:8000/health
```

Use Java 21, Node and Edge for host tests. Run against local fictional data. The restart check briefly interrupts PostgreSQL. Test users, example messages, archived and recovered fixtures and their append-only histories persist.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test --workers=1
Pop-Location
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
```

[Claims](http://localhost:3000/claims) · [Recovery history](http://localhost:3000/claims?recovered=true) · [Swagger](http://localhost:3000/swagger-ui/index.html) · [Spring](http://localhost:8080/actuator/health) · [FastAPI](http://localhost:8000/health) · [Mailpit](http://localhost:8025) · [RabbitMQ](http://localhost:15672) · AMQP 5672 · PostgreSQL 55432 · MinIO 9000/9001 · SMTP 1025.

For a manual check, use two browser profiles to report the same fictional item. Open the match and select Claim this item. Link the lost report and submit proof. In the second profile choose Claims → Start review → Approve claim. Use the claimant's latest Mailpit message at collection. Confirm the return and inspect Recovery history from both profiles. See [detailed steps and limits](CLAIMS_AND_RECOVERY.md).

## Decisions and learning

The verification question is fixed. The finder reviews disputes locally. Proof is one JPEG or PNG, subject to existing image limits. Linking an unchanged lost report is optional. Delivery after commit is best effort. Local Mailpit is shared and unsuitable for real secrets. The eight-digit code expires in ten minutes. It permits five guesses, a one-minute resend cooldown and three issues per rolling hour. Approval and AI similarity confer no access to other users' evidence.

[Eight interview questions, answers and exercise](INTERVIEW_PREPARATION.md) cover concurrency, idempotency, transaction rollback, private evidence, code storage, queuing and database costs.

**Recommended next phase** is Phase 7, participant-only chat and notification delivery.
