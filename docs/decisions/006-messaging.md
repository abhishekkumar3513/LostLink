# 006 · Transactional outbox and RabbitMQ

Accepted for Phase 5. Use a database trigger and one mutable processing job per report. Only the latest report revision matters. This avoids a database commit followed by a lost publish and reuses the job table for delayed retries. Row leases permit recovery after process death. Request IDs fence stale results. Delivery is at least once.

Use two work queues and a shared dead-letter queue. Spring ranks inside the result transaction. A separate matching queue would introduce another consistency boundary without an independent consumer here. Notifications and asynchronous mail await their respective phase. Kafka-style event replay is unnecessary for the current workload.

Use a lightweight Pika process to call the existing cached CPU model service. This adds an internal HTTP hop while keeping memory use and model initialization independent of worker restarts. Java remains the sole business database writer. See [flow and limits](../RABBITMQ.md).
