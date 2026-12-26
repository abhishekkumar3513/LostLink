# LostLink status · 2026-12-26

**Current boundary** — Phases 0 through 11 implemented. [Final handoff](docs/PHASE_11.md) · [Demo](docs/DEMO.md) · [Interview guide](docs/INTERVIEW_PREPARATION.md) · [GitHub repository](https://github.com/abhishekkumar3513/LostLink).

[Phase 10](docs/PHASE_10.md) adds testing, request tracing, CI and the optional [monitoring profile](docs/MONITORING.md). Run setup.ps1 and rebuild backend, worker and frontend. V9 remains current. The local stack has nine application services plus Prometheus and Grafana. See [JMeter results](docs/PERFORMANCE.md), [deployment](docs/DEPLOYMENT.md) and [troubleshooting](docs/TROUBLESHOOTING.md). Hosted GitHub Actions execution remains unverified.

[Phase 9](docs/PHASE_9.md) adds V9, optional private routes, public category caching, feedback snapshots and offline supervised comparisons. Run setup.ps1 before Compose for Redis. Nine services healthy after database restart. Maven 35, Vitest 8, Edge 8 and Python ranking tests 3 passed. See [measurements](docs/PERFORMANCE.md) and [training](docs/ML_TRAINING.md). Keep exact vectors and weighted scoring live.

Read [Phase 8](docs/PHASE_8.md) and [organizations and administration](docs/ORGANIZATIONS.md). V8 adds approval, scoped membership, desk intake, matching consent, moderation and audit records. Start in com.lostlink.organization and com.lostlink.admin, or frontend/src/reports/Organizations.tsx and Admin.tsx. No admin account was seeded. Team permissions belong to accepted memberships. Public report ownership stays with the finder throughout desk custody.

Read [Phase 7](docs/PHASE_7.md), [chat and notifications](docs/CHAT_AND_NOTIFICATIONS.md) and [the OneDrive build option](docs/DOCKER_SETUP.md). V7 adds messages and alerts. The existing Spring backend owns the WebSocket endpoint and the notification consumer. Tests passed for Maven 25, Vitest 7 and Playwright 7. Keep the application on one instance until the STOMP registry and delivery coordination support replicas.

See [Phase 6](docs/PHASE_6.md) and [claims and recovery](docs/CLAIMS_AND_RECOVERY.md). V6 enables private verification, proof, claim decisions, handover and participant history. Entry points are com.lostlink.claim and frontend/src/reports/Claims.tsx. Re-run setup.ps1 to add HANDOVER_SECRET.

Start with [Phase 5](docs/PHASE_5.md) and [the messaging guide](docs/RABBITMQ.md). V5 is applied. Re-run setup.ps1 for the broker and worker secrets. Owner refresh now returns 202. JobMessaging, ProcessingJobs and worker/worker.py are the main entry points.

See [Phase 4](docs/PHASE_4.md) and [matching engine](docs/AI_MATCHING_ENGINE.md). Two cached CPU models are ready. V4 is applied. Matching lives in com.lostlink.matching, ml-service and frontend/src/reports/Matches.tsx. Keep lostlink_models and rerun setup.ps1 for new keys.

Read the [Phase 3 report](docs/PHASE_3.md) and [report architecture](docs/decisions/004-reports.md). Flyway V3 added shared reports, private notes, spatial and relational indexes, media reservations and owner-only profile photos. Entry points are com.lostlink.item.ReportController and frontend/src/reports/Workspace.tsx. Search, dashboard, map, creation, updates and report history are available to verified members.

Read [AGENTS.md](AGENTS.md), [requirements](docs/REQUIREMENTS.md), [brief](docs/PRODUCT_BRIEF.md), [Phase 2 report](docs/PHASE_2.md) and [security](docs/SECURITY.md). Local .env has generated values and is ignored.

## Running at last check

| Compose service | Host | Key source |
|---|---|---|
| rabbit, healthy | 127.0.0.1:5672 and http://localhost:15672 | docker-compose.yml, lostlink_rabbitdata |
| worker, healthy | internal only | worker/worker.py |
| frontend, healthy | http://127.0.0.1:3000 | frontend/src/App.tsx, infrastructure/nginx/nginx.conf |
| backend, healthy | http://127.0.0.1:8080 | backend/src/main/java/com/lostlink/status |
| ml, healthy | http://127.0.0.1:8000 | ml-service/main.py |
| postgres, healthy | 127.0.0.1:55432 | infrastructure/postgres, lostlink_pgdata |
| mailpit, healthy | http://localhost:8025 and SMTP 1025 | docker-compose.yml |
| minio, healthy | 127.0.0.1 ports 9000 and 9001 | infrastructure/minio, lostlink_photos |

Nginx serves React and proxies /api/v1, /swagger-ui/index.html and /v3/api-docs. Java calls PostgreSQL and FastAPI. Actuator, FastAPI health and the connectivity dashboard are live. Two models ready. V1 search extensions and V2 identity succeeded on PostgreSQL 16.16 with vector 1.0.0 and postgis 3.7.0. See [all endpoints](docs/API_REFERENCE.md).

IdentityService and SecurityConfig in com.lostlink.auth implement verification, login, rotating sessions, password recovery, protected profiles and admin suspension. AccountRoutes.tsx and session.ts provide the UI and client. Mailpit captures local mail. Browser and independent Java transaction tests leave fictional members and archived or recovered fixtures. No administrator seed.

```powershell
docker compose up -d --build
docker compose ps
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1
docker compose logs -f
docker compose down
```

Use [setup](README.md) on fresh or older checkouts. See [Phase 6 results](docs/PHASE_6.md), [Phase 5 worker checks](docs/PHASE_5.md) and [test commands](docs/TESTING.md).

## Next work and constraints

Portfolio preparation concludes the requested roadmap. Publication requires separate authorization. Preserve V1–V9. Keep permission checks on cached and ranked data. Durable job handling is live on a single broker. No production resilience or real-world ranking accuracy claims.

Known limits include best-effort mail, a per-JVM throttle shared by proxy users, substring search, external map tiles and local MinIO root credentials. Replace these credentials with a restricted service identity before deployment. The orphan cleanup timer was not exercised over its full grace period.

Keep credentials local. Flyway currently receives the local bootstrap password inside the backend. Isolate migrations before deployment. Base image series and OS packages may change across clean rebuilds. Hybrid end-to-end execution, production security and backup restoration remain unverified. Keep V1 immutable. Never reset the volume as a troubleshooting step.
