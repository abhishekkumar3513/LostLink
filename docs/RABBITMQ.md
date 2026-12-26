# Background matching

## Phase 7 notification delivery

The Spring NotificationWorker publishes persistent notification.v1 messages to the separate durable direct exchange lostlink.notifications with key deliver. The body is an ASCII database ID. The notice ID supplies the message and correlation IDs. The listener consumes notification.queue with manual acknowledgement and prefetch one. It rechecks delivery state and recipient preferences before using SMTP. A completed notice is skipped on redelivery. A lost publication retries after ten seconds. Missing work is reclaimed after a two-minute lease. SMTP errors use waits of 10, 20 and 40 seconds. The fourth failure rejects the message to notification.dead.queue via dead. Review failed rows and SMTP acceptance before replay because external delivery and SQL commit are separate. [Workflow](CHAT_AND_NOTIFICATIONS.md).

A report can be saved while the worker is down. PostgreSQL remembers the work. The worker asks Java for the current public inputs, requests real inference from FastAPI and publishes the answer. Spring commits the ranking before acknowledging the result.

```mermaid
sequenceDiagram
  participant B as Member
  participant S as Spring
  participant P as PostgreSQL
  participant R as RabbitMQ
  participant W as Python worker
  participant M as FastAPI
  B->>S: Create or edit
  S->>P: Commit report, image links and job together
  S-->>B: Saved
  S->>P: Claim due event with five minute lease
  S->>R: Persistent request
  R-->>S: Publisher confirm
  R->>W: Deliver one request
  W->>S: Authenticated GET with event ID
  S-->>W: Public features and linked JPEGs
  W->>M: Protected embedding request
  M-->>W: Versioned normalized vectors
  W->>R: Publish result and wait for confirm
  W->>R: Acknowledge request
  R->>S: Deliver result
  S->>P: Lock current revision and job, rank, save and finish
  S->>R: Acknowledge result
  B->>S: Read matches and current job
```

## Contract and topology

Spring declares durable direct exchange lostlink.jobs and three durable queues. Processing and result queues route rejected deliveries to the same exchange under dead. Both consumers use manual acknowledgements and prefetch one. Publishers use persistent JSON messages, mandatory routing and correlated confirms or Pika confirm mode.

| Key | Queue | Consumer |
|---|---|---|
| request | item.processing.queue | worker/worker.py |
| result | embedding.results.queue | JobMessaging.consume |
| dead | processing.dead.queue | Local operator inspection only |

Schema 1 contains eventId, eventType, schemaVersion, correlationId, reportId, reportVersion, createdAt, attempt and payload. Requests use embedding.requested and an empty payload. The event ID references the authorized input endpoint. Results use embedding.result with their own event ID and requestId, plus either vectors or a failure code. The correlation survives processing retries. A new revision or deliberate refresh starts a new correlation. Never put a credential, signed URL, private note or photo bytes in RabbitMQ. Treat queued vectors as sensitive.

## State machine and failure handling

* V5 inserts or replaces the current processing_jobs row on report creation or change. Rollback removes the change and its intent together. Closure cancels work. A single current row per report bounds storage and discards obsolete generations. This is operational state, with no historical audit trail.
* ProcessingJobs.claim uses FOR UPDATE SKIP LOCKED to claim one due row in a single SQL statement. A one-second task claims up to eight per tick. SENT means leased for delivery. It includes time waiting for broker confirmation. An uncertain publication retries after five seconds. A publisher crash or missing result makes the same ID eligible again after five minutes. Broker downtime can delay delivery indefinitely without consuming the four inference attempts.
* The worker fetches /internal/jobs/{eventId} using X-Worker-Key. Spring verifies the secret, live job, report revision, member status and linked photos. A stale reference returns 404 and the worker acknowledges it. Spring holds MinIO credentials. Python only receives the authorized public features. The worker uses X-ML-Key for FastAPI and never loads another copy of the models.
* Input, storage, inference, vector contract or persistence failures move the next attempt into the SQL outbox with a new request ID. The delays are 3, 6 and 12 seconds. A fourth failure sets FAILED and rejects the result to the dead-letter queue. Malformed envelopes are rejected directly. A PostgreSQL outage during failure recording leaves the lease available for later recovery.
* MatchService.apply locks the source before the job, matching the edit path. Only a current SENT request can finish. The ranking, vector writes and DONE transition share one transaction. A duplicate can cause redundant inference but cannot repeat a committed write. A single backend serializes ranking locally. Multiple backend replicas could race while matching complementary reports and need coordination.
* An owner refresh returns 202. DONE or FAILED restarts at attempt one. Active work coalesces. Previously saved results may remain visible during a refresh. ML_ENABLED=false pauses publication. Restoring it resumes pending work. The reconciliation task checks existing model and policy revisions once a minute.

## Local operation

Run setup.ps1 and Compose as in the README. RabbitMQ uses lostlink_rabbitdata and a stable hostname. The loopback ports are 5672 and [management 15672](http://localhost:15672). Use the lostlink user with RABBIT_PASSWORD from local .env. Changing the bootstrap password in .env alone does not change a user on an existing volume.

```powershell
docker compose ps
docker compose logs --tail 40 worker backend
docker compose exec -T rabbit rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers
docker compose exec -T postgres psql -U postgres -d lostlink -c "SELECT state, failure, count(*) FROM processing_jobs GROUP BY state, failure"
```

Check the owner's comparison page and correlation ID in the API. Restore a failed dependency, wait for model readiness and refresh a failed job. Leave dead letters in place for investigation. Avoid blind replay of old results. Production needs scoped broker identities, transport encryption, retention rules for dead letters, alerting and replicated infrastructure.

See [test commands](TESTING.md), [matching math](AI_MATCHING_ENGINE.md) and [decision](decisions/006-messaging.md).
