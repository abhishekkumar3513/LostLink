# ADR 001 · Foundation choices

Accepted for Phase 1. Revisit when independent scaling or deployment becomes measurable.

* Java 21 and Spring MVC supply blocking JDBC, validation and transactional services with familiar debugging. A modular monolith keeps claim, report and custody commits local. Separate deployments would add network failure and consistency work. Guard module boundaries in reviews.
* PostgreSQL gives keys, locks, partial indexes and joins across claims and membership. Document flexibility in MongoDB would still require enforcing relationships across records. PostGIS and pgvector keep candidate filtering close to permissions. They add image size and migration privileges. V1 enables both without guessing embedding dimensions.
* Flyway records ordered checksums. Startup can fail on drift, which avoids silently rewriting a persistent schema. Keep the runtime pool separate from migrations. Move migration credentials to a deployment job before hosting.
* Python isolates inference libraries and their resource lifecycle. The cost is an HTTP contract, timeout handling and eventually message compatibility. The health path proves connectivity without allocating model memory.
* A single Nginx origin serves built assets and routes API calls. This avoids browser access to internal DNS and a permissive development CORS policy. Rebuild static assets after edits or use the Vite proxy.
