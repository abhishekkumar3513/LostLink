# LostLink · AI-powered lost and found

[![LostLink verification](https://github.com/abhishekkumar3513/LostLink/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/abhishekkumar3513/LostLink/actions/workflows/verify.yml)

LostLink helps people and collection desks reunite lost items with their owners. If you report a “blue backpack” and someone finds a “navy bag,” LostLink compares the photos, descriptions, location and timing to explain why they might match. The finder reviews private evidence and verifies a single-use code before recording the return.

[Five-minute demo](docs/DEMO.md) · [Quick start](#run-locally-on-windows) · [Technical walkthrough](docs/PROJECT_OVERVIEW.md) · [Database](docs/DATABASE_DESIGN.md) · [Benchmarks](docs/PERFORMANCE.md)

![LostLink comparing two fictional backpack reports with explanations](docs/screenshots/comparison.png)

*Local browser session with illustrated test uploads and live CPU inference. The percentage shows how the reports rank against each other. It gives no estimate of ownership probability.*

## How a return works

1. A verified member publishes a lost or found report. Public search supports keywords, distance and a temporary route. Private notes and exact coordinates stay out of matching.
2. A worker generates text and image vectors. Spring checks eligibility and combines similarity, distance, attributes and time. Members can compare candidates and give feedback.
3. The finder reviews private proof and can chat with the claimant. A collection desk can record custody. Organization permissions and matching consent are checked separately.
4. Approval reserves the item. A successful handover records one recovery and closes competing claims. PostgreSQL enforces the reservation even when approvals race.

```mermaid
flowchart LR
  UI[React 19 + TypeScript] <-->|HTTP and STOMP via Nginx| J[Java 21 / Spring Boot]
  J --> DB[(PostgreSQL 16 + PostGIS + pgvector)]
  J --> S[(Private MinIO)]
  J --> C[(Redis categories)]
  J --> E[Mailpit]
  J <-->|Jobs and results| Q[RabbitMQ]
  Q <--> W[Python worker]
  W -->|Fetch eligible inputs| J
  W --> F[FastAPI / MiniLM + OpenCLIP]
```

[Deployment diagram](docs/ARCHITECTURE.md) · [HTTP contracts](docs/API_REFERENCE.md) · [Identity](docs/SECURITY.md) · [Messaging](docs/RABBITMQ.md) · [Operations](docs/MONITORING.md)

## Run locally on Windows

Install Git and start Docker Desktop with Linux containers. Run these commands in PowerShell. The first build needs network access for dependencies and roughly 700 MB of model weights. Keep the generated `.env` private.

```powershell
git clone https://github.com/abhishekkumar3513/LostLink.git
Set-Location LostLink
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
docker compose config -q
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:3000/api/v1/status
```

Repeat the status command until `modelsLoaded` is `2` and `inference` is `ready`. Open [LostLink](http://localhost:3000), register with a fictional address and verify through [Mailpit](http://localhost:8025). Follow the [demo](docs/DEMO.md) in two browser profiles to try a complete return.

Explore [Swagger](http://localhost:3000/swagger-ui/index.html) and [Spring health](http://localhost:8080/actuator/health). For OneDrive build errors or port conflicts see [Docker setup](docs/DOCKER_SETUP.md) and [troubleshooting](docs/TROUBLESHOOTING.md).

## Verify and stop

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke.ps1
# Optional protected Prometheus and Grafana
docker compose --profile monitoring up -d --wait prometheus grafana
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/monitoring.ps1
# After the demo and tests
docker compose --profile monitoring stop
```

[Full test commands](docs/TESTING.md) cover Maven, Python, Vitest and Playwright. Keep the named volumes for data and cached models. Use only fictional data on this loopback development stack. See [deployment limits](docs/DEPLOYMENT.md) before considering external access.

## What the measurements show

| Local experiment | Observed result | Engineering decision |
|---|---|---|
| One 1 km corridor query over 10,000 synthetic rows | Same 23 hits in 133.538 ms by scan and 0.998 ms with GiST | Use indexed spatial filtering |
| 30 vector probes | HNSW returned 239 of 300 exact neighbors and took 332.728 ms versus 326.761 ms exact | Keep exact search at this scale |
| JMeter with two threads | 84 measured samples, zero errors. Median create 35 ms, keyword 21 ms, radius 22 ms | Use as a local baseline only |
| 116 simulated test queries | Recall@3 of 0.9310 weighted and 0.9741 random forest | Keep weighted ranking live pending real object-level evaluation |

[Benchmark methodology](docs/PERFORMANCE.md) · [Offline ML evaluation](docs/ML_TRAINING.md) · [Recorded results](docs/benchmarks/phase9-synthetic.json). These experiments establish neither production capacity nor real-world accuracy.

## Explore the repository

- [backend](backend) contains the Spring Boot modular monolith, Flyway migrations and PostgreSQL integration tests.
- [frontend](frontend) contains the Vite, React and Tailwind client and browser scenarios.
- [worker](worker) handles RabbitMQ deliveries. [ml-service](ml-service) serves embeddings and contains offline ranking experiments.
- [scripts](scripts) contains local setup and verification. [Project status](PROJECT_STATUS.md), [delivery gates](docs/DEVELOPMENT_ROADMAP.md) and the [changelog](CHANGELOG.md) trace implementation through Phase 11.
