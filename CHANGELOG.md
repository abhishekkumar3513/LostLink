# Changelog

## Phase 11 · 2026-12-26

- Added a [demo](docs/DEMO.md), opt-in Playwright gallery, walkthrough, current schema diagrams, resume copy and interview rehearsal based on recorded experiments.
- Updated the project entry points. No runtime changes or migration. See [verification](docs/PHASE_11.md).

## Phase 10 · 2026-12-26

* Added internal Prometheus scraping, a provisioned Grafana dashboard, request correlation, worker timing and JSON logs.
* Added a fresh Testcontainers migration test, keyboard and axe checks, local JMeter workloads, a Biome lint gate and GitHub Actions verification.
* Updated gateway headers, hashed asset caching, JVM settings and local operator guides. See [Phase 10](docs/PHASE_10.md).

## Phase 9 · 2026-12-26

* Added a disposable Redis category cache, scoped active feed indexes, private PostGIS corridor search and versioned owner feedback in V9.
* Added reviewed-data export, offline logistic regression and random forest training, precision-recall outputs and reproducible [benchmarks](docs/PERFORMANCE.md). See [Phase 9](docs/PHASE_9.md).

## Phase 8 · 2026-12-26

* Added organization approval, invitations, scoped permissions, multiple desks, custody records, inventory, public organization filtering and mutual consent for recommendations.
* Added real database analytics, user and category controls, dispute and flag review, report moderation and audited decisions. See [verification](docs/PHASE_8.md).

## Phase 7 · 2026-12-25

* Added claim-scoped WebSocket/STOMP conversations, read receipts, blocking and private moderation reports.
* Added V7 inbox and email preferences, a Spring RabbitMQ notification worker, match and claim events, opt-in expiry and reminders.
* Added a OneDrive build workaround and tests for privacy, persistence, duplicate delivery and retry handling. See [Phase 7](docs/PHASE_7.md).

## Phase 6 · 2026-12-24

* Added private claims with optional photo proof, claimant and finder permissions, manual review, disputes, withdrawal, rejection and single-winner approval.
* Added Flyway V6 reservations, keyed idempotency receipts, throttled single-use handover codes, recovery records and append-only custody history.
* Added in-app Claims and Recovery history, concurrent transaction tests and a browser test from automatic matching through collection. See [Phase 6](docs/PHASE_6.md).

## Phase 5 · 2026-12-24

* Added a persistent RabbitMQ service and Python worker, V5 transactional outbox, bounded processing retries, dead letters, confirmed publication and idempotent result handling.
* Owner refresh now returns 202. Match reads include job progress and failure codes. Added recovery tests and the [operator guide](docs/RABBITMQ.md).

## Phase 4 · 2026-12-24

* Added cached CPU encoders, protected inference, model readiness and real image and text tests.
* Added Flyway V4, bounded candidate retrieval, adjustable scoring and persisted explanations with automatic invalidation.
* Added owner-only match and refresh endpoints with responsive comparisons. See [verification](docs/PHASE_4.md).

## Phase 3 · 2026-12-24

* Added V3 shared reports, 16 categories, owner-only identifying notes, versioned edits, closure and withdrawal.
* Added private MinIO storage, normalized report and profile photos, PostGIS filters, map, dashboard and report history.
* Verified with Java, Vitest, two-account browser tests and separate storage restart checks.

## Phase 2 · 2026-12-24

* Added V2 identity schema, Spring Security, JWT access, rotating refresh families, CSRF, password management, account activation and suspension.
* Added Mailpit, mobile-friendly account forms, profile preferences, real SQL integration checks and concurrent refresh tests.
* Updated setup to preserve existing values and add missing secrets. Existing V1 remains unchanged.

## 0.1.0 · 2026-12-24

* Phase 0 established product scope, decision records, proposed contracts, lifecycle rules, data model and interview exercises.
* Phase 1 added the Docker Compose foundation, V1 search extensions, real connectivity dashboard, OpenAPI, readiness checks and automated verification.
* Corrected HTTP client test binding, reduced the frontend Docker context, updated audited frontend dependencies and switched Python tests to HTTPX ASGITransport.
