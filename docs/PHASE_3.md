# Phase 3 · Lost and found item management

**Completed locally on 24 December 2026.** Windows 11, Java 21, Docker Desktop Linux containers, real PostgreSQL and MinIO, Edge desktop and mobile viewport. See [setup](../README.md), [HTTP contracts](API_REFERENCE.md), [storage schema](DATABASE_DESIGN.md), [ADR 004](decisions/004-reports.md) and [interview lab](INTERVIEW_PREPARATION.md).

## Acceptance checklist

| Result | Evidence |
|---|---|
| Pass · Docker and Flyway | Six healthy services. V1 and V2 retained. V3 applied. Smoke suite verified category catalog, PostGIS and vector operators, OpenAPI, CSRF and PostgreSQL restart |
| Pass · Shared reports | Created lost and found items, edited a report, withdrew one and closed the other. A stale transition returned 412 |
| Pass · Private photos | Uploaded two PNGs through the mobile form and received normalized JPEG. Anonymous API access returned 401 and direct bucket reads returned 403. Removal and withdrawal blocked subsequent reads by a second account |
| Pass · Private information | Owner could read the test note. Another member received null, could not search the note and could not change the report. Profile image retrieval also enforced ownership |
| Pass · Geospatial discovery | Nearby point included, distant centre excluded. Combined keyword, category, brand, colour, time and distance filters. Map marker opened the correct item preview |
| Pass · Dashboard and history | Verified initial empty dashboard, owner-specific counts, paged results, retained owner access and hidden archived reports |
| Pass · Tests | 8 Java tests including 4 real database integration cases, 6 Vitest cases and 5 Playwright tests. TypeScript and Docker builds passed. npm audit reported zero issues after installation |

The first browser report test timed out at the category label. The accessible combobox was present. Selecting by role and accessible name fixed the test. The final full browser suite exercised the previous identity and status checks too. Python code was unchanged and its Docker test layer was cached. No inference or performance measurements were made.

## Implementation inventory

* Added backend/src/main/java/com/lostlink/item/Reports, ReportController, ReportService, ReportQueries, ReportErrors, PhotoStore and ImageCodec. Added V3__reports_and_photos.sql, ReportsIT and ImageCodecTest. Updated backend/pom.xml and application.yml. The MinIO Java client is 8.5.17.
* Added frontend/src/reports modules for Workspace, Details, Editor, AreaMap, Photo, data, styles and tests, plus frontend/e2e/reports.spec.ts. Updated session.ts, AccountRoutes.tsx, App.tsx and npm manifests. Added Leaflet 1.9.4, its types and TanStack Query 5.
* Added infrastructure/minio/Dockerfile with a pinned source release. Updated docker-compose.yml, .env.example, local ignored configuration, infrastructure/nginx/nginx.conf and PowerShell verification scripts. Ports 9000 and 9001 are bound to loopback. Volume lostlink_photos holds object data. PostgreSQL remains on 55432.
* Updated project memory, README, changelog, ADRs, design docs, API, tests, Docker, security and interview guides. No global tool installations, external deployment or Git push.

## Reproduce from the repository root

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

The Java script includes reports despite its historical name. Database test transactions roll back. Playwright creates fictional accounts, email messages, reports and test images in local storage. Successful report runs leave the items closed or withdrawn. Repeated runs can hit the existing one-minute throttle.

## Walkthrough

1. Register two fictional accounts using [Mailpit](http://localhost:8025) and separate browser profiles. Visit [Dashboard](http://localhost:3000/dashboard).
2. Publish a report with two safe test photos and a private note. Use a public landmark and approximate coordinates.
3. From [Explore](http://localhost:3000/explore) in the second profile, search by title, apply a radius and switch to Map. Check the note and editing actions are absent.
4. From [My reports](http://localhost:3000/reports) in the first profile, edit a field, remove a photo and withdraw the report. Refresh the second profile. Confirm the owner can still view it.

**English.** One report can have several photos. Java checks who can view each image. The database searches rounded locations and keeps the identifying note separate.

**Hinglish.** Photos private bucket mein hain. Java pehle permission check karta hai. Map par approximate location dikhti hai aur private note sirf report banane wale ko milta hai.

## Limits

Only verified members can browse active reports. Location rounding does not guarantee anonymity. External map tiles require connectivity. The cleanup timer, production backup restore and hybrid stack have not been fully exercised. Browser captures use test data. Storage uses local credentials and must be hardened before public deployment. No public signed links, route search, claim submission, chat or model matching yet. Next is Phase 4, real CPU embeddings and explainable ranked suggestions.
