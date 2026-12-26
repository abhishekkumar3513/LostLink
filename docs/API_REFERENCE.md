# HTTP contract

## Phase 9 · Authenticated operations

* POST /api/v1/search/route accepts points (2–32 latitude/longitude objects with lat and lng), widthKm (0.1–25 km on either side), optional kind LOST or FOUND, and zero-based page (0–10000). Returns the normal 12-item page with distanceKm from the route, sorted nearest then ID. Cache-Control is no-store. Use the request body only.
* POST /api/v1/items/{id}/matches/{candidate}/feedback accepts version, candidateVersion and confirmed (boolean). Returns 204 for a recorded or corrected vote. Ownership is required, the recommendation must be current, and stale visible revisions return 409. An unavailable pair returns 404.
* GET /api/v1/categories uses Redis with SQL fallback. GET /api/v1/admin/overview adds cache counters. Existing authorization applies.

## Phase 8

See [organization and admin endpoints](ORGANIZATIONS.md) for payloads, access requirements, pagination and conflict handling. Search accepts organization as a UUID. The live schema is available in [Swagger](http://localhost:3000/swagger-ui/index.html).

## Phase 7 conversations and alerts

Routes below use /api/v1 with the existing verified bearer session. The normal browser request helper supplies CSRF headers on writes. A conversation ID is the claim UUID. The client never chooses the recipient.

| Route | Operation |
|---|---|
| GET /conversations?page=0 | Page of 20 summaries ordered by latest message, then claim creation. Includes peer display name and unread count. |
| GET /conversations/{id} | Current participant summary with block and lifecycle state. |
| GET /conversations/{id}/messages?before=123 | Newest first, max 40, optional exclusive cursor. Returns id, mine, body, sentAt and readAt. |
| POST /conversations/{id}/messages | JSON clientId UUID and body of 1–2000 characters. Returns numeric message ID. |
| POST /conversations/{id}/read | JSON through with highest displayed ID. Returns 204. |
| POST /conversations/{id}/block | JSON blocked boolean for the member pair. Returns 204. |
| POST /conversations/{id}/report | JSON reason of 3–500 characters. Returns 204. |
| GET /notifications?before=123 | Newest first, max 30, optional exclusive cursor. |
| GET /notifications/counts | Unread alerts and messages, counted separately. |
| POST /notifications/{id}/read or /notifications/read-all | Mark own notifications read, 204. |
| GET or POST /notifications/preferences | Four booleans named matches, claims, messages and reminders for email delivery. |
| GET or POST /items/{id}/expiry | Owner-only. Write days from 1–365 or 0 to disable. Returns at as UTC timestamp or null. |

Missing membership returns 404. A block or suspended peer prevents sending with 403. Closed threads and conflicting client UUIDs return 409. Rapid messages can receive 429. STOMP connects on /ws using the Authorization bearer header in CONNECT. Subscribe to /user/queue/inbox or /user/queue/chat/{claimId}. Send to /app/chat/{claimId} with the same JSON draft and application/json content type. Read [the guide](CHAT_AND_NOTIFICATIONS.md) for refresh and delivery semantics.

## Matching and processing jobs

* GET /api/v1/items/{id}/matches returns source, state, threshold and matches. Each result includes rank, item and evidence with score, components, effective weights, distanceKm, elapsedHours and reasons. The state is PENDING, READY or UNAVAILABLE. An empty READY list means no current suggestion passes the filter.
* GET also returns job with reportId, reportVersion, eventId, correlationId, attempt, createdAt, state and failure. Job states are QUEUED, SENT, RETRY, DONE, FAILED and CANCELLED. The last state is internal since an inactive report cannot serve matches.
* POST /api/v1/items/{id}/matches/refresh takes no body and returns 202. Poll GET for completion. An existing queued or in-flight job is reused. The previous ranking can remain visible during regeneration.
* Internal GET /internal/jobs/{eventId} requires X-Worker-Key and a current SENT job. It returns the public model input with Cache-Control no-store. It is excluded from the browser proxy and OpenAPI.
* Both require a verified member's bearer token. Anonymous requests get 401, other members get 403 for active reports and unavailable reports return 404.
* POST /internal/embed on FastAPI accepts only text and images (base64 JPEG array). Requires X-ML-Key. Returns text, images, textModel and imageModel. Wrong credentials return 403, invalid images 422 and a busy or cold encoder 503. Keep this route internal.

## Diagnostics

Import [the OpenAPI JSON](http://localhost:3000/v3/api-docs) into an API client or use [Swagger](http://localhost:3000/swagger-ui/index.html). Identity operations require cookies and headers as described below.

| URL | Contract |
|---|---|
| /api/v1/status via 3000 or 8080 | 200 snapshot, Cache-Control no-store. database requires both extensions. ml requires a valid FastAPI health response. modelsLoaded is null if unreachable. |
| /actuator/health on 8080 | Application health including DB. /liveness and /readiness suffixes expose probes. DOWN returns 503. |
| /health on 8000 | FastAPI status, monotonic uptime_seconds and registry size models_loaded |
| /docs and /openapi.json on 8000 | Python Swagger and schema |

```powershell
Invoke-RestMethod http://127.0.0.1:3000/api/v1/status | ConvertTo-Json
```

Observed healthy response

```json
{"database":true,"ml":true,"modelsLoaded":2,"inference":"ready"}
```

The status endpoint returns a representation even during dependency failure. A transport error means downstream state is unknown. Use readiness for orchestration.

## Live identity operations under /api/v1

Send application/json. Before a write, GET /auth/csrf and send its token in X-XSRF-TOKEN with the same cookie jar. For protected requests send Authorization with Bearer and the accessToken obtained at login. The browser client handles this automatically. Passwords require at least 12 characters and at most 72 UTF-8 bytes. Unknown input fields produce 400.

| Method and route | Input → success | Permission |
|---|---|---|
| POST /auth/register | email, password, displayName → 202 | public, USER only |
| POST /auth/verify and /auth/password/reset | single-use token, new password for reset → 204 | token holder |
| POST /auth/login, /auth/refresh | credentials or refresh cookie → 200 short JWT and rotated cookie | active verified user |
| POST /auth/logout | cookie → 204 revoked | session |
| POST /auth/resend and /auth/password/forgot | email → 202 regardless of eligibility | public |
| POST /auth/password/change | currentPassword and password → 204, revoke all sessions | self |
| GET /users/me | 200 id, email, displayName, emailAlerts and roles | self |
| PATCH /users/me | displayName and emailAlerts → 200 profile | self |
| PATCH /admin/users/{id}/suspension | suspended boolean → 204 | platform admin, another account |

Verification and reset use a token field. Reset also requires password. Login takes email and password. Refresh and logout use the ll_refresh cookie. Invalid links return 400. Failed authentication returns 401. Access denied or missing CSRF protection returns 403. Self-suspension returns 409. Throttled requests return 429.

## Live reports under /api/v1

All require a verified session with a bearer header. Write requests use the same CSRF client as account operations. The server derives the caller from the JWT.

| Operation | Behavior |
|---|---|
| GET /categories | 16 category names |
| POST /items | Multipart report and optional repeated images parts. Returns 201 with item and privateDetails |
| PATCH /items/{id} | Full replacement of editable fields with current version and retained photo IDs. 200, 403 for non-owner, 409 if archived, 412 for stale version |
| GET /items/{id} | Active report or owner's archived report. privateDetails is null for other members |
| POST /items/{id}/status | JSON status CLOSED or WITHDRAWN and current version. Terminal transitions only |
| GET /users/me/reports | Active lost count, active found count and archived count |
| GET /search | Returns items and hasMore. Never contains private notes |
| GET /media/{id} | Authorized JPEG with no-store. 404 for inaccessible or detached photos |
| GET or POST /users/me/photo | GET returns zero or one UUID in a list. POST replaces it with a multipart image field and returns 204 |

Example application/json part named report for a new item. Let the HTTP client choose the multipart boundary.

```json
{"kind":"LOST","title":"Blue bag","category":"Bags","description":"Canvas shoulder bag","area":"Main plaza","lat":12.97,"lng":77.59,"occurredAt":"2025-10-01T09:00:00Z","privateDetails":"Hidden stitching","retain":[],"version":0}
```

Optional fields include brand, model, colour, subcategory and attributes. JPEG and PNG files are limited to 5 MiB each, five total including retained photos, 20 megapixels and 8192 pixels per side. Invalid format returns 415 and excessive size returns 413. The edit form cannot change kind or attach another report's media.

Search parameters are q, kind, category, brand, colour, from (inclusive instant), until (exclusive instant), mine, page (zero-based, 12 rows), sort (RECENT, OLDEST, NEAREST) and the combined lat, lng, radiusKm (0.1–500). Nearest ordering requires a centre and radius.

```text
GET /api/v1/search?kind=FOUND&category=Bags&lat=12.97&lng=77.59&radiusKm=5&sort=NEAREST
```

## Ownership and return

All routes below use /api/v1, a current verified member session and the existing bearer and CSRF flow. Both POST routes require a UUID Idempotency-Key. Preserve it across retries of an identical operation. A different payload under that key returns 409. Claimant and finder are determined from the signed-in subject.

| Route | Contract |
|---|---|
| POST /items/{found}/claims | Multipart claim JSON part with details (5–1200 characters), answer (3–800) and optional lostId, plus optional proof JPEG or PNG up to 5 MiB. Returns 201 with claimId and outcome. Another member's active found report only. |
| GET /claims | Current member's incoming and submitted summaries. Optional found UUID, recovered=true, and zero-based page of 20. No proof or private answers. |
| GET /claims/{id} | Participant detail with claim, details, answer, proof flag, expiry, recovery reference, claim history and permitted custody events. |
| GET /claims/{id}/proof | Participant-only processed JPEG, no-store. Hidden or missing proof returns 404. |
| POST /claims/{id}/actions | JSON action, expected claim version and only for HANDOVER an eight-digit code string. Returns 200 with claimId and outcome. |

Finder actions are REVIEW, APPROVE, REJECT, REOPEN and HANDOVER. Claimant actions are WITHDRAW, DISPUTE and RESEND. See [transitions](CLAIMS_AND_RECOVERY.md). Wrong participant role returns 403, an unrelated reader gets 404. Conflicting decisions or versions return 409. Expiry or exhaustion returns 410, an incorrect code returns 422 and a throttled resend returns 429. A wrong attempt commits before the 422 response. Refresh the detail for its current version.

## Future contracts

| Method and route | Input → success | Permission |
|---|---|---|
| POST /search/route | ordered coordinates and corridorM → 200 summaries | requester, no route logs |

Use Idempotency-Key for creation and decisions. Save request digest and result per actor and operation. Sort by (createdAt,id) descending by default, cap pages at 100. Use 400 validation, 401 missing identity, 403 forbidden, 404 hidden resources, 409 state conflict, 429 throttle and 503 unavailable. Return problem details with type, title, status, safe detail, request ID and optional field errors. Redact proofs. Async-only work returns 202 with a job URL.
