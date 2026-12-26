# LostLink engineering guide

Phase 11 completes the portfolio locally. Read docs/PHASE_11.md and docs/DEMO.md before refreshing screenshots. Use isolated fictional data and review images for privacy. Keep benchmark scope and simulated evaluation explicit. No publication or further phase is authorized.

Phase 10 adds no migration. Stop before Phase 11 unless authorized. Read docs/PHASE_10.md, docs/MONITORING.md, docs/DEPLOYMENT.md and docs/TROUBLESHOOTING.md. Run setup.ps1 for monitoring secrets. Keep Prometheus protected. Use low-cardinality metrics. Testcontainers requires Docker and the local lostlink-postgres:16 image. The optional recovery scenario interrupts project services. Never publish images or push without explicit permission.

Phase 9 shipped through V9. Read docs/PHASE_9.md, docs/REDIS.md, docs/PERFORMANCE.md and docs/ML_TRAINING.md. Run setup.ps1 for Redis. Cache public categories only. Keep routes out of storage and URLs. Keep weighted matching live until reviewed physical-object splits justify another model. Never equate synthetic evaluation with real-world accuracy.

Phase 8 shipped through V8. Read docs/PHASE_8.md and docs/ORGANIZATIONS.md. Authorize accepted memberships inside each organization transaction. Lock the organization before its report. Keep proof and conversations participant-only. Check matching_allowed during selection, persistence and delivery. Never seed platform admins. Keep audit history insert-only.

Phase 7 shipped in V7. Read docs/PHASE_7.md and docs/CHAT_AND_NOTIFICATIONS.md. Keep chat scoped to claim participants, authenticate STOMP CONNECT, authorize subscriptions and sends, and preserve block and live-session checks. Never publish private text in broker alerts. Use scripts/build-local.ps1 for OneDrive reparse-point transfer failures.

Claims and handover shipped in V6. Read docs/PHASE_6.md and docs/CLAIMS_AND_RECOVERY.md. Run setup.ps1 for HANDOVER_SECRET. Lock the found report before each claim, preserve the unique reservation and append-only histories, and commit failed attempt counts. Keep proof and codes out of public responses, logs and messaging. Java concurrency tests use independent committed fixtures.

Phase 5 shipped with V5. Read docs/PHASE_5.md and docs/RABBITMQ.md. Start eight services. Preserve lostlink_rabbitdata. Keep processing events small and versioned, enforce current-job checks and keep ack after commit. The opt-in recovery suite interrupts only the local development stack.

Matching shipped in V4. Read docs/PHASE_4.md and docs/AI_MATCHING_ENGINE.md. Preserve lostlink_models and the measured 384/512 vector contracts. Never log inference requests. Run the real probe and matching tests with both models ready.

Reports shipped in V3. Read docs/PHASE_3.md and docs/decisions/004-reports.md. Keep exact coordinates, private notes and profile photos out of search, embedding inputs and logs. Apply visibility again at media fetch and candidate delivery. Preserve lostlink_photos and lostlink_pgdata. Run setup.ps1 on older checkouts to add missing keys. Start the stack before running scripts/identity-tests.ps1, which covers all Java tests.

Identity is live as of Phase 2. Read docs/SECURITY.md. Preserve the explicit public endpoint allowlist, CSRF handling, current account and family checks, and server-owned roles. Use the bearer subject for resource ownership. No privileged seed accounts. Run scripts/identity-tests.ps1 in a separate PowerShell process with the project PostgreSQL service up, then the Playwright suite against the running stack. Keep test addresses fictional and email local to Mailpit.

Read PROJECT_STATUS.md, docs/REQUIREMENTS.md and the relevant section of docs/PRODUCT_BRIEF.md before edits. Work incrementally to the user's requested phase and stop there. This is a portfolio and interview teaching project. Aim for roughly 55% backend, 25% applied ML and 20% UI effort.

* Java 21, Spring Boot 3.x, Maven Wrapper, package by feature under com.lostlink. Java owns business data. Thin controllers, validated DTOs, constructor injection, service transactions, centralized safe errors, no entity serialization. Use records where immutable. Introduce JPA with the first domain entities, ddl-auto validate only.
* PostgreSQL 16 with PostGIS and pgvector. Flyway only, never edit applied migrations. Use constraints and real PostgreSQL integration tests, especially competing approvals. No H2 substitution. Keep Redis disposable.
* React, Vite, TypeScript and Tailwind. Use accessible controls, responsive layouts, honest loading/error states, same-origin API requests and no fake reports or metrics. Lock npm dependencies.
* Python 3.11 FastAPI handles inference. No model downloads before the ML phase. CPU first, optional GPU, normalized versioned embeddings, no private features, no fabricated results. Use RabbitMQ with outbox and idempotent consumers when introduced. Avoid Kafka and premature services.
* Protect secrets, precise coordinates, evidence and answers. Authorize resources and tenants on every path, including subscriptions. Never use ranking to grant ownership. Keep local ports on loopback. No auth bypasses.
* Dockerize each service on introduction. Use health gates, named volumes and configurable ports. Preserve unrelated files, containers and volumes. Never remove data, install global tools, publish, deploy or push without authorization.
* Use Windows PowerShell commands from README.md. Run affected tests and full Compose smoke checks. Keep real integration coverage, diagnose failures, document anything unverified. No fabricated benchmarks.
* Update README, PROJECT_STATUS, CHANGELOG, relevant diagrams, decisions and docs/INTERVIEW_PREPARATION.md each phase. Include plain English, Hinglish, technical flow, source paths, failure handling, questions with answers and an exercise. Follow docs/PHASE_REPORT.md for the handoff. No empty future packages or unused libraries.
