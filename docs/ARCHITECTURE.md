# LostLink architecture

## Phase 10 · Telemetry and verification

```mermaid
flowchart LR
  Browser --> Nginx --> Spring
  Worker -->|timed embedding request| FastAPI
  Worker -->|result and duration| RabbitMQ
  RabbitMQ --> Spring
  Spring -->|aggregate counts| PostgreSQL
  Prometheus -->|private scrape| Spring
  Prometheus -->|internal metrics| RabbitMQ
  Grafana --> Prometheus
  JMeter --> Nginx
```

[Monitoring](MONITORING.md) · [Decision 011](decisions/011-operations.md)

## Phase 9 · Online and offline paths

```mermaid
flowchart LR
  Member -->|public catalog| Spring
  Spring -->|read or fill| Redis
  Spring -->|miss or unavailable| PostgreSQL
  Member -->|private POST| Corridor --> PostGIS
  Member -->|current pair vote| Spring
  Spring -->|snapshot| PostgreSQL
  PostgreSQL -->|numeric export| Review
  Review -->|grouped objects| OfflineTraining
  Synthetic --> OfflineTraining
  OfflineTraining --> Evaluation
```

[Decision 010](decisions/010-performance.md) explains why the offline estimators are isolated from live ranking.

## Phase 8 · Organization boundary

```mermaid
flowchart LR
  Owner -->|report and desk| Spring
  Staff -->|verified membership| Spring
  Moderator -->|platform role| Spring
  Spring -->|lock organization then report| PostgreSQL
  PostgreSQL -->|version change| Outbox
  Outbox --> RabbitMQ --> Worker
  Worker -->|vectors| Spring
  Spring -->|consent check| Recommendations
```

[Organization design](ORGANIZATIONS.md) · [Decision 009](decisions/009-organizations.md)

[High-level design](HIGH_LEVEL_DESIGN.md) · [Low-level design](LOW_LEVEL_DESIGN.md) · [Data model](DATABASE_DESIGN.md) · [HTTP](API_REFERENCE.md) · [Decisions](decisions/001-foundation.md)

## Current Docker deployment

Follow a [single return](PROJECT_OVERVIEW.md) and inspect its [storage invariants](DATABASE_DESIGN.md).

```mermaid
flowchart LR
  B[Browser] -->|3000| N[Nginx + React assets]
  N -->|HTTP backend:8080| J[Spring MVC]
  J -->|JDBC postgres:5432| P[(PostgreSQL 16)]
  J -->|HTTP ml:8000| M[FastAPI]
  M -->|OpenCLIP and MiniLM| Models[(lostlink_models)]
  J -->|Ranked pairs and vectors| P
  J -->|Public categories| C[(Redis)]
  G[Optional Grafana] --> T[Protected Prometheus]
  T -->|Scrape| J
  T -->|Scrape| R
  J -->|SMTP mailpit:1025| S[Mailpit]
  B -->|8025| S
  P --> V[(lostlink_pgdata)]
  J -->|Flyway through V9 and job leases| P
  B <-->|WebSocket /ws| N
  N <-->|STOMP| J
  J -->|Private messages and notices| P
  J -->|Notification IDs| R
  R -->|Notification listener| J
  J -->|Claim reservations and return transactions| P
  J -->|After commit handover email| S
  J -->|Requests| R[RabbitMQ]
  R -->|Work| W[Python worker]
  W -->|Authorized features| J
  W -->|Inference| M
  W -->|Results| R
  R -->|Results| J
  R --> Q[(lostlink_rabbitdata)]
  J -->|S3 API| S3[Private MinIO]
  S3 --> Photos[(lostlink_photos)]
  B -->|Visible tiles| OSM[OpenStreetMap]
```

The [identity module](SECURITY.md), diagnostics and API docs are live. Nginx resolves the backend using Compose DNS. Flyway runs with the local bootstrap role and Hikari uses lostlink_app. Readiness requires the database. Liveness excludes downstream checks. Compose gates startup and restarts exited processes. Health status alone does not restart a container.
