# Storage and invariants

## V9 · Feedback and recovery

The ranking_features view projects active eligible pairs into numeric features. match_feedback references both reports, revisions and the acting account. A before-insert claim trigger captures a ranking_snapshot when eligible features exist. The training_pairs view prefers linked recoveries, omits conflicting votes and excludes claims without positive verification unless owners provided explicit feedback. No route table is created. See [migration](../backend/src/main/resources/db/migration/V9__retrieval_feedback.sql).

## V8 · Organizations

```mermaid
erDiagram
  users ||--o{ organization_members : joins
  organizations ||--o{ organization_members : authorizes
  organizations ||--o{ collection_desks : operates
  collection_desks o|--o{ item_reports : tracks
  collection_desks o|--o{ custody_events : records
  organizations o|--o{ audit_events : scopes
  users ||--o{ audit_events : acts
```

The compound foreign key (org, desk) binds both identifiers to one desk. Intake checks keep held items active. The runtime role can insert and read audit rows. See [V8](../backend/src/main/resources/db/migration/V8__organizations.sql).

## V7 communication

```mermaid
erDiagram
  CLAIMS ||--o{ CHAT_MESSAGES : contains
  CLAIMS ||--o{ CONVERSATION_REPORTS : flagged
  USERS ||--o{ CHAT_MESSAGES : writes
  USERS ||--o{ CHAT_BLOCKS : blocks
  USERS ||--o{ NOTIFICATIONS : receives
  USERS ||--o| NOTIFICATION_PREFERENCES : chooses
```

Claims define membership through claimant_id and the found report owner. A unique sender and client UUID makes a message retry safe. The application can update only read_at on stored messages. A per-claim ID index supports paging and a partial index covers unread rows. Member pairs identify directed blocks. One conversation report per actor and claim prevents duplicate flags. The recipient and dedup key uniquely identify each notification. A due index covers pending or leased rows. V7 also adds optional expires_at with a partial active report index and a trigger for claim notifications.

## V6 claims and recovery

```mermaid
erDiagram
  ITEM_REPORTS ||--o{ CLAIMS : receives
  USERS ||--o{ CLAIMS : submits
  CLAIMS ||--o{ CLAIM_HISTORY : records
  CLAIMS ||--o{ CLAIM_REQUESTS : deduplicates
  CLAIMS ||--o| HANDOVER_CODES : challenges
  CLAIMS ||--o| RECOVERIES : completes
  MEDIA_OBJECTS o|--o| CLAIMS : proves
  ITEM_REPORTS ||--o{ CUSTODY_EVENTS : tracks
```

V6 extends the lifecycle with RESERVED for found reports and RECOVERED for both kinds. The composite kind FK requires a found target. The service verifies optional linked lost ownership and snapshots its version. One active claim per claimant and found report, and one reserved claim per found report, are partial unique indexes. Disputes preserve the prior reservation flag. Completion keeps it true. Recoveries are unique by found report, claim and non-null linked lost report. A composite FK prevents cross-report recovery. The app role can insert and read history and custody rows without modification or deletion privileges.

A trigger records found and reported events, including backfill for older reports. Closing, withdrawing or recovering the found report rejects unresolved rival claims in the same transaction. V4 invalidation and V5 job cancellation still run. See [transaction boundaries](CLAIMS_AND_RECOVERY.md).

## V5 transactional outbox

V5__processing_outbox.sql adds processing_jobs keyed by report_id, unique correlation_id and event_id, a constrained state and attempt counter, created_at, updated_at, due_at and failure. A partial index covers queued, leased and retry jobs. A report trigger atomically enqueues new revisions and cancels inactive ones. Active reports with existing embeddings start as DONE. Policy reconciliation handles old versions. ProcessingJobs.claim uses SKIP LOCKED and transaction boundaries described in [the messaging guide](RABBITMQ.md).

## V4 derived data

```mermaid
erDiagram
  ITEM_REPORTS ||--o| REPORT_EMBEDDINGS : generates
  REPORT_EMBEDDINGS ||--o{ IMAGE_EMBEDDINGS : contains
  ITEM_IMAGES ||--o| IMAGE_EMBEDDINGS : identifies
  REPORT_EMBEDDINGS ||--o{ MATCH_RESULTS : lost
  REPORT_EMBEDDINGS ||--o{ MATCH_RESULTS : found
```

V4__matching.sql stores a 384-dimensional text vector per report version currently indexed and 512 dimensions per linked image. Both model revisions and the scoring policy sit on the parent row. The pair key is (lost_id, found_id) with a unit-interval score, JSONB evidence and timestamp. Java enforces direction and eligibility. PostgreSQL enforces pair uniqueness and distinct IDs. Version and status changes trigger cascading invalidation. Rank depends on the viewer's current eligible set. Read [the matching decision](decisions/005-matching.md).

V1 enables vector and postgis. PostgreSQL supplies pg_extension and Flyway owns flyway_schema_history. The bootstrap script creates the application login on an empty volume.

V2 adds users, roles, user_roles and session_tokens. Each account has a unique canonical email and optimistic version. User roles use a composite primary key. A SHA-256 digest identifies each random single-use token. A partial unique index enforces one unconsumed refresh token per family. Expired rows are purged hourly. Application grants exclude user deletion and role catalog changes.

## V3 report schema

```mermaid
erDiagram
  USERS ||--o{ ITEM_REPORTS : owns
  CATEGORIES ||--o{ ITEM_REPORTS : describes
  ITEM_REPORTS ||--|| ITEM_PRIVATE_DETAILS : protects
  ITEM_REPORTS ||--o{ ITEM_IMAGES : orders
  ITEM_IMAGES o|--|| MEDIA_OBJECTS : references
  USERS ||--o| PROFILE_PHOTOS : sets
  PROFILE_PHOTOS o|--|| MEDIA_OBJECTS : references
```

Sixteen canonical categories use name as the key. Subcategories allow user-entered specifics. Both report kinds share one table with a geography point, occurrence instant, audit timestamps and version. GiST supports ST_DWithin. Active partial indexes cover recency and kind/category/time. The owner index serves My reports. Each image occupies one of five positions and a media UUID can appear only once in item_images. Private notes have a separate projection. Removed uploads become eligible for cleanup after an hour from initial staging. Closed reports retain attached photos for owner history.

## Report and processing relationships through V9

Selected relationships from the [applied migrations](../backend/src/main/resources/db/migration). Each match references two reports. The two edges distinguish their roles.

```mermaid
erDiagram
    users ||--o{ item_reports : owns
    categories ||--o{ item_reports : classifies
    item_reports ||--o| item_private_details : protects
    item_reports ||--o{ item_images : includes
    item_reports ||--o| processing_jobs : schedules
    item_reports ||--o| report_embeddings : describes
    item_reports ||--o{ match_results : lost
    item_reports ||--o{ match_results : found
    organizations ||--o{ organization_members : accepts
    users ||--o{ organization_members : joins
    organizations ||--o{ collection_desks : operates
```

## Claim and recovery relationships

```mermaid
erDiagram
    users ||--o{ claims : submits
    item_reports ||--o{ claims : found
    item_reports o|--o{ claims : linkedLost
    claims ||--o{ claim_history : records
    claims ||--o{ chat_messages : scopes
    claims ||--o| recoveries : completes
    item_reports ||--o| recoveries : returnedFound
    item_reports o|--o| recoveries : resolvedLost
```

A found report can attract many claims. The partial unique index on reserved claims narrows that set to at most one winner. Unique recovery references protect the final record even after a client retry. A nullable lost link supports a claimant who finds the listing directly. See [the transaction sequence](PROJECT_OVERVIEW.md).
