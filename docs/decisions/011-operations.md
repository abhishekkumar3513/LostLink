# 011 · Keep monitoring optional and delivery local

Accepted 26 December 2026.

Prometheus pulls aggregate Micrometer and RabbitMQ data. Grafana queries Prometheus with a provisioned read-only data source configuration. The application starts without either monitoring process. The worker returns an optional elapsed time alongside vectors. Start the updated backend before sending new worker results. Existing messages without a duration still work. A committed matching job increments throughput once. Queue age, retries and a successful inference round trip are different observations.

Keep account, report and exact path identifiers out of metric labels. Use a generated request ID in HTTP logs and the existing correlation ID across durable job retries. Store audit history in SQL separately from process telemetry.

Build and exercise an ephemeral stack on CI. Local lint and integration results cannot certify execution on a hosted runner. Publishing, hosting credentials and paid deployment remain outside this workflow. See [monitoring](../MONITORING.md) and [deployment](../DEPLOYMENT.md).
