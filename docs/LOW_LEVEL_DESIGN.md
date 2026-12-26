# Component and lifecycle design

```mermaid
flowchart LR
  App[App.tsx ServiceStatus] -->|fetch| Controller[StatusController]
  Controller --> C[Connectivity.check]
  C --> JdbcClient --> pg_extension
  C --> RestClient --> Health[main.py health]
  C --> Snapshot --> Controller
```

The controller sets no-store. A synchronous check queries the extension catalog, releases the SQL connection, then calls Python. It neither holds a transaction over HTTP nor shares mutable per-request state. Failures are handled independently. A small record carries only service flags and the model count. This keeps browser code independent of Docker hosts. A manual refresh avoids polling idle tabs.

## Account authorization (Phase 2)

```mermaid
sequenceDiagram
  actor User
  User->>Auth: Register with email and password
  Auth->>DB: USER only, BCrypt hash and token digest
  Auth->>Mailpit: Verification link
  User->>Auth: Consume token, then login
  Auth-->>User: Short JWT and HttpOnly refresh cookie
  User->>Auth: Refresh with CSRF protection
  Auth->>DB: Rotate once or revoke reused family
  User->>API: Bearer token and resource ID
  API->>DB: Check account, ownership and membership
```

## Phase 6 recovery workflow

```mermaid
stateDiagram-v2
  [*] --> ACTIVE: publish
  ACTIVE --> WITHDRAWN
  ACTIVE --> CLOSED
  ACTIVE --> RESERVED: approve claim
  RESERVED --> ACTIVE: release
  RESERVED --> RECOVERED: valid OTP
  ACTIVE --> RECOVERED: linked lost report
  RECOVERED --> [*]
```

Processing follows the separate [job state machine](RABBITMQ.md). Review leaves a report active until approval. Claims progress SUBMITTED → UNDER_REVIEW → APPROVED → COMPLETED. A dispute from rejection or approval freezes handover until the finder rejects or reopens review, or the claimant withdraws. Keep the report reserved during disputes over an approved claim. Close rival claims upon recovery. Reject unlisted transitions with 409.

## Concurrent approval

```mermaid
sequenceDiagram
  participant A as Reviewer A
  participant P as PostgreSQL
  participant B as Reviewer B
  A->>P: Lock found report FOR UPDATE
  B->>P: Request same lock and wait
  A->>P: Check state, reserve claim, append history and commit
  P-->>A: Approved
  P-->>B: Lock granted on updated row
  B->>P: Recheck eligibility, roll back
  P-->>B: Conflict
```

Lock the found report before the claim. Replay an identical idempotency key and request digest with its original result. Reject a changed payload. Persist the reservation, report transition, challenge and receipt atomically. Send mail after commit. Verify OTP under lock with expiry, attempt budget, resend throttle and one-use digest. Commit failed attempt counts even when verification fails. Test with independent transactions synchronized at a barrier.

## Chain of custody

Live events are FOUND, REPORTED, RESERVED, RELEASED and RETURNED. The diagram below also shows planned organization events. See [the implemented workflow](CLAIMS_AND_RECOVERY.md).

```mermaid
flowchart LR
  Found --> Submitted --> Received --> Stored
  Stored --> Transferred --> Received
  Stored --> Collected --> Returned
  Found --> Returned
```

Each physical action appends actor, UTC timestamp, report, optional desk and reason. Corrections append compensating events. Return and recovery commit together. Restrict UPDATE and DELETE on custody history for the application role.
