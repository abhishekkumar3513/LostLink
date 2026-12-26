# 007 · Serialize decisions on the found report

Phase 6 keeps claim approval, reservations and return in Spring and PostgreSQL. RabbitMQ jobs can recommend a report. A delayed message cannot decide ownership.

Two reviewers can act on different claims for one item. Locking each claim separately permits both decisions to pass their initial checks. Use the shared found row as the first domain lock, then the claim. A partial unique index enforces one reservation. Claim versions protect browser actions, and persisted idempotency receipts protect retries.

Use one private verification question about a distinguishing detail and a separate free-text identification field. A finder compares the answers to the item and private notes. Proof is optional. Model desk transfers and independent dispute resolution when organization roles are available.

Store one live challenge per claim. Email is sent after commit using the current local SMTP infrastructure. The database stores only a keyed digest and metadata. Verification failures return an outcome inside the transaction so the count commits before the controller returns HTTP 422. Keep the recovery, code use and custody event atomic. See [implementation details](../CLAIMS_AND_RECOVERY.md).
