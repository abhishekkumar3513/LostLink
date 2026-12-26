# From a report to a recovery

Use this walkthrough with the [deployment diagram](ARCHITECTURE.md), [ER diagrams](DATABASE_DESIGN.md) and [browser demo](DEMO.md). The central design question is what must still be true when a slow prediction or a second approval arrives.

**In plain English**, the search engine finds plausible bags. A person checks private details. The database protects the final handover.

**Hinglish** — Photo aur description se shortlist banti hai. Finder private detail check karta hai. Agar do approvals ek saath aayein, database ek hi claim ko reserve hone deta hai.

## 1. Establish identity and limit exposure

Trace [Spring security](../backend/src/main/java/com/lostlink/auth/SecurityConfig.java) and [identity](../backend/src/main/java/com/lostlink/auth/IdentityService.java). The browser keeps its access token in memory. Refresh uses an HttpOnly cookie and CSRF protection. Rotation, family checks and current account state matter when an old token resurfaces. Resource ownership comes from the authenticated subject.

[ReportService](../backend/src/main/java/com/lostlink/item/ReportService.java) handles writes. The shared report table carries kind, status and version. Public projections round location to two decimal places. Private answers stay separate. Private MinIO objects require visibility checks even if the caller knows an image ID. [ReportQueries](../backend/src/main/java/com/lostlink/item/ReportQueries.java) is the place to trace search. A route is sent by POST and excluded from storage and URLs. Redis only caches the public category catalog.

## 2. Survive a slow worker

```mermaid
sequenceDiagram
    participant J as Spring
    participant D as PostgreSQL
    participant Q as RabbitMQ
    participant W as Worker
    participant M as FastAPI
    J->>D: Commit report and triggered processing job
    J->>D: Lease eligible work
    J->>Q: Publish versioned request
    Q->>W: Deliver request
    W->>J: Request current eligible inputs
    W->>M: Encode public text and pictures
    M-->>W: Normalized vectors
    W->>Q: Publish result and wait for confirm
    W->>Q: Acknowledge request
    Q->>J: Deliver result
    J->>D: Lock and check job, version and state
    alt Current result
        J->>D: Commit derived data
    else Duplicate or stale
        J->>D: Finish without applying obsolete vectors
    end
    J->>Q: Acknowledge after commit
```

Read [ProcessingJobs](../backend/src/main/java/com/lostlink/matching/ProcessingJobs.java), [JobMessaging](../backend/src/main/java/com/lostlink/matching/JobMessaging.java), the [worker](../worker/worker.py) and [inference service](../ml-service/main.py). The V5 trigger queues work in the report transaction. Publishers lease rows with `SKIP LOCKED`. A crash after publication can cause another delivery. Each retry has a new event ID while correlation stays stable. A closed report must stay closed even if its old result arrives after a newer edit.

## 3. Explain the shortlist

[MatchStore](../backend/src/main/java/com/lostlink/matching/MatchStore.java) and [Ranker](../backend/src/main/java/com/lostlink/matching/Ranker.java) separate candidate retrieval and scoring. Look for active opposite-kind reports owned by other people. Combine text, photo, category/time and spatial candidates, then deduplicate. Recheck organization eligibility at selection, persistence and delivery. Changes to matching consent can hide a previously saved result.

MiniLM contributes 384 dimensions and OpenCLIP 512. Compare like vectors with like vectors. The best photo pair contributes 40%, text 25%, distance 15%, attributes 10% and time 10% at full coverage. Distance decays over 5 km and time over 168 hours. The policy also penalizes implausible ordering. With no image signal, the available weights sum to 60 if all others exist, so text contributes 25/60 of the available weight. The default shortlist uses a 0.48 cutoff and up to ten results. [Matching details](AI_MATCHING_ENGINE.md) explain the individual signals.

## 4. Prove one physical return

Trace [ClaimService](../backend/src/main/java/com/lostlink/claim/ClaimService.java), [Handover](../backend/src/main/java/com/lostlink/claim/Handover.java) and [ClaimIT](../backend/src/test/java/com/lostlink/claim/ClaimIT.java). A retried HTTP request and two distinct claimants are separate concurrency problems. The request key, fingerprint and receipt handle retries. Competing actions serialize on a shared found row before locking the individual claim.

```mermaid
sequenceDiagram
    participant A as Approval A
    participant DB as PostgreSQL
    participant B as Approval B
    A->>DB: Lock found report then claim A
    B->>DB: Wait on same found report
    A->>DB: Reserve A and commit
    DB-->>B: Lock granted with updated state
    B->>DB: Recheck and refuse competing approval
    A->>DB: Later verify code under lock
    alt Incorrect
        A->>DB: Commit failed attempt count
    else Valid
        A->>DB: Consume code and insert recovery
        A->>DB: Close report and rivals, append history, commit
    end
```

A partial unique index protects the reservation. An approved claim in dispute retains its reservation and freezes verification. A wrong code must persist the attempt even though the user sees a failure. Codes have a ten-minute lifetime and five attempts. A linked lost report can close only if it is still the claimant's eligible unchanged report. Staff release desk custody to the finder before approval. [Claim rules](CLAIMS_AND_RECOVERY.md) and [organization rules](ORGANIZATIONS.md) cover exceptions.

## 5. Follow the notification and inspect failure

[ChatService](../backend/src/main/java/com/lostlink/chat/ChatService.java) limits the conversation to claim participants. STOMP checks start at CONNECT and continue on subscriptions and sends. Broker alerts carry identifiers. Avoid putting proof or chat text in logs, metrics or routing keys. See [chat and notifications](CHAT_AND_NOTIFICATIONS.md).

When processing stalls, compare backlog, failed jobs and successful worker round trips in [Grafana](MONITORING.md). A fast embedding call excludes queue wait. Check the [troubleshooting guide](TROUBLESHOOTING.md) before retrying. If a cache read fails, SQL can still serve categories. Losing PostgreSQL prevents safe approval, so the application cannot simply proceed from cached state.
