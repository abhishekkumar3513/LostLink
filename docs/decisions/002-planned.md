# ADR 002 · Proposed decisions for later phases

These are design commitments to validate before implementation.

| Requirement | Choice and trade-off |
|---|---|
| Media | MinIO private objects avoid large database rows. Reconcile abandoned uploads because SQL and object operations cannot share one transaction. |
| Work distribution | RabbitMQ acknowledgments, routing and retry queues suit bounded tasks. Kafka replay and partition management offer little value for the current work queue. Expect duplicates. |
| Reliable publication | Transactional outbox closes the commit-to-publish gap. Confirm publication, deduplicate by consumer and event, and monitor relay lag. |
| Claim correctness | Row locks serialize hot approvals. Use a partial unique index as a second guard. Optimistic versions suit occasional edits. Contention increases wait time. |
| Caching | Consider Redis cache-aside for measured category bottlenecks. Version keys on committed edits, expire entries, fall back to SQL on misses. Never authorize from cached search data. |
| Ranking | Evaluate the transparent baseline against logistic regression and random forest. Split by physical object, report retrieval recall and ranking quality, and keep a rollback model. |
