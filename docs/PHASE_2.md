# Phase 2 · Authentication and user management

**Complete on 24 December 2026.** Verified on the Windows 11 Docker Desktop environment described in the [foundation report](PHASE_REPORT.md).

| Acceptance | Result |
|---|---|
| V2, roles and account authorization | Passed. Four Java tests including PostgreSQL rollback fixtures for suspension, reactivation, purpose and expiry |
| Registration, resend, verification, login and profile | Passed. Mobile Edge exercised the UI, save, reload and change password |
| Token rotation, replay, logout and reset | Passed. Concurrent requests produced one 200 and one 401. Both access tokens were then rejected |
| CSRF, CORS and privilege injection | Passed. Missing CSRF and foreign origin rejected, registration with roles rejected |
| Frontend tests and build | Passed. Four Vitest tests, TypeScript and Vite production build, npm audit zero reported vulnerabilities |
| Live browser and API suite | Passed. Four Playwright tests including both previous status checks at 1440 and 390 pixels |
| Docker and persistence | Passed. Five healthy containers. Smoke suite passed and SQL confirmed V1 and V2 after database restart |

The initial run exposed lost navigation feedback, an error dispatch that changed CSRF rejection to 401 and a test that depended on Swagger ordering. Navigation now transitions with session state, internal error dispatch preserves the response, and the test locates the actual status operation. A second run exposed a stale CSRF fixture and a premature page change during logout. With fresh CSRF headers and an explicit navigation check, all four passed twice. No outstanding Phase 2 test failures. Seven fictional USER records and local mail remain. Production deployment, external mail delivery and hybrid startup were not tested.

See [current verification status](../PROJECT_STATUS.md), [API contracts](API_REFERENCE.md), [security flow](SECURITY.md), [design decision](decisions/003-sessions.md) and [interview exercises](INTERVIEW_PREPARATION.md).

## Delivered

Verified registration, resend, login, logout, JWT access, refresh rotation and replay response, password reset and change, profile editing, email alert preference, role checks and a platform-admin suspension/reactivation endpoint. No privileged test account is seeded. Profile pictures require the media pipeline in Phase 3. Organization membership, an admin dashboard and notification delivery remain future work.

## File and dependency inventory

* Created backend/src/main/java/com/lostlink/auth with Account, Accounts, IdentityController, IdentityService, IdentityErrors, SecurityConfig, AuthThrottle, TokenStore and AccountMail. Added V2__identity.sql, AuthThrottleTest, IdentityIT and scripts/identity-tests.ps1. Updated pom.xml, application.yml and Connectivity.java. Added Spring Data JPA, Security, OAuth2 Resource Server, Mail and Validation managed by Boot 3.5.16.
* Created frontend/src/AccountRoutes.tsx, account.css, session.ts, session.test.tsx and frontend/e2e/identity.spec.ts. Updated App.tsx, main.tsx, status.spec.ts and npm manifests. Added React Router 7, React Hook Form 7, Zod 4 and the resolver adapter.
* Changed docker-compose.yml, .env.example, scripts/setup.ps1, scripts/smoke.ps1 and the ignored local environment. Added Mailpit v1.27.8 on loopback 8025 and SMTP 1025. No new database volume. Java and frontend images rebuilt. PostgreSQL and ML service code unchanged.
* Updated README, project memory, changelog, setup, architecture, low-level design, database, API, testing and interview documentation. Added this report, security notes and ADR 003.

## Reproduce in PowerShell

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose up -d --build --wait
docker compose ps
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/identity-tests.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1 -RestartDatabase
Push-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test --workers=1
Pop-Location
```

Use the restart test outside other test runs. Java integration fixtures roll back. Browser tests create persistent example.test accounts and local messages. Running the suite repeatedly in one minute may hit the auth limiter. No mail is relayed externally.

## Manual acceptance

1. Open [registration](http://localhost:3000/register). Use a fictional address and a unique test password. Check validation and request a new verification link.
2. Open [Mailpit](http://localhost:8025) and use the newest link. Confirm the email, then sign in and save a name and notification preference. Reload the page.
3. Change the password. Sign in again, sign out, then request a reset. Try redeeming the same reset link twice. The second request must fail.
4. Inspect [OpenAPI](http://localhost:3000/swagger-ui/index.html). An anonymous GET to [your profile](http://localhost:3000/api/v1/users/me) returns 401 without an explicit bearer header. See [README](../README.md) for Java 8080, Python 8000 and database 55432.

**English.** LostLink checks both a signed access token and whether the login remains active. A password reset closes all sessions.

**Hinglish.** JWT valid hone ke baad bhi server check karta hai ki session active hai ya nahi. Password reset karte hi purane sessions band ho jaate hain.

Review the [Phase 2 interview answers](INTERVIEW_PREPARATION.md) on transaction boundaries, locks, replay detection, cookies and database trade-offs. The next phase is lost and found reports, private media, locations and search.
