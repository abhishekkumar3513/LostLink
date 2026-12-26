# LostLink | Java backend and applied machine learning

## Project description

Built a Docker Compose lost-and-found application with Java 21, Spring Boot, PostgreSQL, React and Python. Combined geographic search and multimodal matching with private claim review, organization collection desks and a single-use handover workflow.

## ATS-friendly bullet options

Choose three that fit the role. Keep the experimental qualifiers with each number.

- Implemented Spring Boot REST APIs with JWT authentication, refresh-token rotation, role checks and organization-scoped authorization for reports, claims and desk custody.
- Enforced single-item reservations using PostgreSQL row locks and a partial unique index. Verified one winner across 100 competing approval attempts in an integration test.
- Built a transactional outbox and RabbitMQ pipeline with publisher confirms, retries and version checks to prevent stale inference results from updating edited reports.
- Integrated FastAPI, MiniLM and OpenCLIP with pgvector to rank lost and found reports using text, photos, distance, attributes and time.
- Benchmarked PostGIS corridor search on 10,000 synthetic rows. A local GiST query returned the same 23 hits in 0.998 ms versus 133.538 ms for a sequential scan.
- Evaluated five ranking approaches on 116 held-out simulated queries. Weighted ranking reached 93.1% Recall@3 and an offline random forest reached 97.4%.
- Developed a responsive React and TypeScript interface with participant-only STOMP messaging, notifications and Playwright tests for claim review and recovery.

## Evidence to revisit before submitting

[Concurrency test](../backend/src/test/java/com/lostlink/claim/ClaimIT.java) · [Messaging guarantees](RABBITMQ.md) · [Local timings](PERFORMANCE.md) · [Synthetic evaluation](ML_TRAINING.md) · [Browser coverage](../frontend/e2e/reports.spec.ts).

Use the project description only for work you can explain and accurately attribute. The app runs locally. The experiments do not establish production throughput, actual recovery rates or performance on real photographs.
