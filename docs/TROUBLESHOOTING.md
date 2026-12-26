# Troubleshooting LostLink

Start with docker compose --profile monitoring ps, then inspect the affected service with docker compose logs --tail 80 SERVICE. Redact credentials and private identifiers before sharing diagnostics. Avoid printing resolved Compose environment values. Use docker compose config -q for validation.

| Symptom | Diagnostic and recovery |
|---|---|
| Missing variable or failed interpolation | Run scripts/setup.ps1. Check that existing values were populated. Recreate the changed services. Keep database credentials consistent with the initialized volume. |
| Port already used | Inspect local listeners. Change the matching *_PORT in .env, then recreate the service. Update WEB_ORIGIN and test origins as needed. Never stop an unrelated service. |
| BuildKit invalid file request | Use scripts/build-local.ps1 for plain-file staging. Include worker for Phase 10. Use the original root Compose file to start the stack. |
| Backend startup failure | Inspect the first Flyway or datasource cause in the JSON logs. Check the PostgreSQL image has vector and PostGIS. Compare recorded migrations to version-controlled SQL. Restore applied files instead of editing history. |
| ML loading or failed | Check GET /health on ML_PORT and ML logs. Check disk, model volume permissions, checksum validation and network access. Wait for two loaded encoders. Retry using the pinned model cache utility. |
| Jobs remain queued | Check the job state and correlation ID. Inspect docker compose exec -T rabbit rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers. Check worker connectivity and ML readiness. Refresh a failed report after fixing its dependency. Avoid replaying messages without verifying versions. |
| Slow category reads | Inspect hit, miss and fallback counters in Admin. Test docker compose exec -T redis redis-cli ping. Check the password and TTL. SQL fallback permits reads while Redis is unavailable. |
| Grafana cannot sign in | Check GRAFANA_PORT and the original persisted administrator credential. Use Grafana account recovery for an existing volume. Do not discard the volume. |
| Dashboard empty | Wait two scrapes after API traffic. Check Prometheus Targets and scripts/monitoring.ps1. Recreate backend and Prometheus together if METRICS_SECRET changed. Zero traffic can produce an undefined ratio. Check rabbitmq_prometheus on the broker. |
| Browser tests time out | Check session verification in Mailpit, local origin, Playwright browser channel, two loaded models and the auth throttle. Run a single worker. Wait for the current throttle minute to expire after repeated runs. |
| Testcontainers cannot start | Start Docker Desktop, verify the local lostlink-postgres:16 image and Docker API access. The helper container also needs its image available. Do not replace these tests with H2. |
| JMeter missing or failing | Run scripts/get-jmeter.ps1 with Java 21. Use the local web and Mailpit ports. Inspect the run-specific CSV and log in .local. Failed iterations may leave fictional active reports. Investigate before retrying. |

The opt-in failure simulation intentionally interrupts local dependencies. If interrupted, run docker compose up -d --no-build --wait and wait for model readiness before smoke checks. Keep named volumes intact.
