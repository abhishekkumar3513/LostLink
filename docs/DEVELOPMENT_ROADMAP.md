# Delivery gates

See [Phase 10](PHASE_10.md) for testing, monitoring and delivery checks. [Phase 11](PHASE_11.md) completes the local portfolio. Publication is outside scope.

Each phase includes code, tests, Docker, documentation and interview notes. Stop at the agreed boundary.

| Phase | Demonstration required |
|---|---|
| 0 Design | Review scope, system boundaries, invariants, REST and state diagrams |
| 1 Foundation | Build the stack, verify real probes, SQL and restart persistence |
| 2 Identity | Register, verify via Mailpit, login, rotate/revoke, reset, edit profile and test forbidden access |
| 3 Reports | Publish both kinds with private MinIO media, search geography and verify visibility on map |
| 4 Matching | Generate real CPU embeddings and explain an eligible ranked pair with missing features |
| 5 Messaging | Move jobs through RabbitMQ outbox, recover from duplicate and stale events |
| 6 Return | Race approvals and prove single-use handover and immutable history |
| 7 Communication | Restrict STOMP channels and deliver notifications per preference |
| 8 Organizations | Prove desk isolation and scoped moderation with audited analytics |
| 9 Optimization | Measure cache, spatial and vector trade-offs, evaluate supervised ranker on held-out items |
| 10 Operations | Run CI, Playwright recovery, security and load checks, instrument optional monitoring |
| 11 Portfolio | Rehearse the return, capture screenshots and prepare evidence-backed interview materials |
