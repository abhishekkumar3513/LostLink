# Interview lab

## Phase 11 · Final rehearsal

Start with the [one-minute pitch and two-minute explanation](INTERVIEW_GUIDE.md). Draw the [return transaction](PROJECT_OVERVIEW.md) from memory, then use the [topic questions and follow-ups](INTERVIEW_GUIDE.md#practice-questions) to test your answers. Run the [five-minute demo](DEMO.md) and select [resume bullets](RESUME.md) you can defend. Earlier chapters below cover implementation details by phase.

### Explain the backpack example at three levels

**English** — The app shows why two bags look alike. Only the finder can approve the claim. A one-time code records collection.

**Hinglish** — Do bags same dikh sakte hain. Finder pehle private detail verify karta hai. Code sahi hone par return record hota hai.

**Technical** — The [browser scenario](../frontend/e2e/reports.spec.ts) submits two reports, waits for the asynchronous comparison, then submits a private claim. [Ranker](../backend/src/main/java/com/lostlink/matching/Ranker.java) builds an Evidence record with component scores, weights and a list of reasons. The captured 89% score covers one pair. [ClaimService](../backend/src/main/java/com/lostlink/claim/ClaimService.java) applies state and authorization checks independently of that value.

- **Algorithms** — An exact scan of N eligible text vectors of dimension D takes O(ND) arithmetic for distances. One pair needs O(1) extra accumulator space. Comparing every combination of P and Q images takes O(PQ × 512) arithmetic. These costs exclude SQL filtering, ordering and disk reads.
- **Operating systems** — CPU-bound inference competes for cores with other containers. A separate worker lets the HTTP request finish before that computation. More worker processes can increase memory pressure without improving throughput.
- **Networking** — API responses and STOMP updates can arrive in either order. The capture waits for visible match evidence and decoded images before saving the comparison. A RabbitMQ acknowledgement concerns a delivery. The browser must still read the authorized resource.
- **Design trade-off** — Drawing the upload fixture in the browser avoids storing user photos. The end-to-end test needs a running broker and two ready models. A mocked response would miss failures across those boundaries.

## Phase 10 · Operating and testing the system

1. **Why run a fresh database in addition to the shared integration suite?** A retained local volume can hide missing bootstrap steps. A clean database verifies migration order and the second run proves Flyway sees no pending versions.
2. **Why use separate request and job IDs?** HTTP requests end quickly. A job can be retried after the browser disconnects. A stable job correlation ID lets the team trace those attempts.
3. **Why avoid user IDs as metric labels?** The resulting number of series grows with the user base and can expose personal information. Route patterns and bounded result labels keep metrics useful.
4. **How does the latency histogram work?** Prometheus computes a rate for each cumulative bucket, sums by upper bound and estimates a percentile. An empty window supplies no usable latency.
5. **Why was the first category sample slow?** JMeter started the Groovy engine and HTTP client on that path. Dedicated warmup samples separate those costs from subsequent requests.
6. **How do ready messages differ from failed jobs?** Broker depth counts queued deliveries, including retained dead letters. A FAILED database row reflects exhausted attempts for the latest report generation.
7. **Does automated accessibility testing establish conformance?** It detects a subset of detectable issues. Keyboard workflows, focus order, zoom, screen readers and dynamic errors need human testing as well.
8. **What does the release workflow guarantee?** It defines checks for an ephemeral deployment on a runner. A clean workflow lint result establishes syntax and static checks only. Hosted execution and real deployment need separate evidence.

**Exercise.** Run the local load scenario twice. Compare the p95 from the client CSV to the five-minute Grafana estimate, then explain the effects of bucket interpolation, traffic mix, polling and the sample window.

## Phase 9 · Performance and ranking

1. **Why cache categories only?** They are identical for verified users and rarely change. Claims, ownership, personal searches and consent depend on current state.
2. **Why invalidate after commit?** A reader can repopulate old values before commit. Evicting after commit narrows this race. Expiration bounds an overlapping stale fill or lost eviction.
3. **Why keep SQL when Redis is available?** A small ordered table can beat an extra network hop and JSON parsing. Redis here reduces database traffic but measured slower on this laptop.
4. **How does a corridor differ from a set of circles?** Distance is measured to all segments of the line. A midpoint far from either waypoint can still qualify. GiST reduces candidates before exact distance checks.
5. **Why retain exact vectors?** The synthetic HNSW test missed 61 of 300 exact neighbors after filtering. Its measured batch time did not justify the recall loss.
6. **What is label leakage?** If photos of one physical bag appear in both training and test sets, the model may memorize it. Stable object groups keep all associated reports in one partition.
7. **Why exclude unconfirmed matches?** A user may never see a valid suggestion. An absent response provides no negative evidence.
8. **How do MRR and Recall@3 differ?** MRR rewards an earlier first relevant result. Recall@3 measures the fraction of all positives in the first three. With one positive per query, Recall@3 is a top-three hit rate.

**Exercise.** Re-run scripts/retrieval.sql with a different ef_search in a separate copy. Record neighbor recall and query time. Explain why this cannot estimate whether a returned bag belongs to the claimant.

## Phase 8 · Organizations and administration

1. **Why use membership rows?** Someone may administer A and work at B. A global role cannot express both scopes. The server checks the acting account, organization, acceptance and role on each operation.
2. **What prevents a forged desk ID?** The service validates the approved organization and desk together. A composite foreign key also rejects inconsistent rows.
3. **Can two staff receive an item twice?** The first transition locks the report and increments its version. A stale request fails before another custody event can be written.
4. **Why check matching permissions on read?** A previously scored pair can outlive consent. Filtering before ranking also keeps ineligible results from consuming the retrieval budget.
5. **What can an administrator do in a dispute?** An independent reviewer may reject or reopen a disputed claim through the existing transition logic. Neither decision authorizes handover.
6. **Why can recovery rate be undefined?** With zero lost reports the denominator is zero. SQL NULL becomes a dash. A confirmed return without a linked lost report still counts as a recovered found item.
7. **How strong is an append-only audit?** The application role cannot edit or delete existing entries. A privileged database operator remains trusted. Business changes and audit inserts commit together.

**Exercise.** Use two approved teams and complementary reports. Enable both teams, refresh matching and inspect the result. Disable one team and read both lists again. Explain why public search remains available and why the previous score alone no longer authorizes a recommendation.

## Phase 7 · Messaging and notifications

**English.** The finder and claimant can arrange collection privately. If either closes the browser, the stored messages and alerts are available when they return.

**Hinglish.** Claimant aur finder private chat mein collection plan kar sakte hain. Socket disconnect ho jaaye toh bhi messages database mein safe rehte hain. Reconnect par app latest history fetch karti hai.

**Technical walkthrough.** frontend/src/reports/Communication.tsx connects through Nginx to auth/SocketConfig. ChatController accepts HTTP writes or a STOMP draft. ChatService identifies the pair from the claim, saves a line and an alert in one transaction and publishes an application event. ChatUpdates pushes refresh signals after commit. NotificationWorker uses RabbitMQ and the current preferences before sending a generic Mailpit email. See [the sequence diagram](CHAT_AND_NOTIFICATIONS.md).

1. **Why use both WebSocket and HTTP?** A long-lived connection gives low-latency change hints. HTTP returns a durable message ID and retrieves a participant-scoped snapshot. Reconnecting tabs can recover even if signals were missed.
2. **Why check a subscription after login?** Authentication identifies the member. Authorization must still check that this claim belongs to them. The server rejects arbitrary broker destinations and checks blocks, token expiry, family activity and the account.
3. **How does retry avoid duplicate messages?** The sender and client UUID are unique. An identical retry of an open conversation returns the existing ID. Reusing the key for a changed body or claim gives a conflict.
4. **Why a read cursor?** Suppose the user saw line 41 and line 42 arrived just before the receipt. The update stops at 41 and touches only unread incoming messages. Reading alerts alone leaves line 42 unread.
5. **What can race with a block?** Another claim between the same pair can still be receiving messages. A transaction-scoped advisory lock over sorted member IDs serializes a send against the block across these claims.
6. **Why separate the email queue?** A slow SMTP destination should not hold up ML work. Publisher confirms, leases and manual acknowledgements cover broker failures. A process crash after SMTP acceptance but before SQL completion can still duplicate mail.
7. **What are the main costs?** An indexed recent-history lookup seeks into the claim and ID B-tree then reads at most 40 rows. The inbox summary can aggregate across many claims. Each socket consumes connection state and each outbound authorization uses database reads. Measure these costs before adding replicas.
8. **What happens to expiring reports?** Only a user-selected deadline schedules closure. One deduplication key per deadline prevents repeated reminders. V6 closes unresolved rivals and V5 cancels stale jobs. Reserved items are exempt until released.

**Exercise.** Use two profiles. Send two messages, mark all alerts read on the recipient side and inspect the unread message counter before opening the thread. Predict which database fields change when the conversation opens. Then block the sender and explain which checks reject a new delivery.

## Phase 6 · Exactly one return

**English.** Two people may claim a similar bag. The finder reviews each person's private evidence. Approval sets the bag aside. The final handover code records one return.

**Hinglish.** Do log ek hi bag claim kar sakte hain. Finder dono ke private answers check karega. Database ek waqt par sirf ek reservation allow karta hai. Sahi code milne par handover aur history dono ek saath save hote hain.

**Technical walkthrough.** Frontend reports/Claims.tsx sends a multipart claim through session.ts. The JWT subject reaches ClaimController. ClaimService coordinates PhotoStore, JdbcClient and TransactionTemplate. A partial unique index in V6 backs the row locks. Handover issues a challenge and sends mail after commit. ClaimQueries returns participant-scoped records. Trace [an example with transaction boundaries](CLAIMS_AND_RECOVERY.md).

1. **Why lock the report first?** Two different claims do not share a claim row. The report is the shared resource. FOR UPDATE makes the second transaction see the first decision. The partial index independently rejects duplicate reservations.
2. **Why also use a version?** A stale browser can act minutes after the finder reopened review. The version check rejects the old intent. Row locks last only until a transaction ends.
3. **How do retries stay safe?** A transaction-scoped advisory lock serializes a member's repeated key. A keyed request fingerprint detects changed input. Returning a stored receipt avoids another send, attempt or return.
4. **Why return an invalid-code outcome before sending 422?** Throwing a runtime exception inside the transaction could roll back the attempt increment. Commit the failure count and history, then map that result to HTTP 422.
5. **Why a keyed digest?** The input space for an eight-digit code is small. A separate secret and claim-specific random nonce protect stored verification data. A fresh challenge replaces the previous one. The verifier checks expiry, actor, state, attempts and consumption.
6. **Why send mail after commit?** SMTP cannot join the PostgreSQL transaction. Sending before commit could deliver a code for a rolled-back claim. A mail failure after commit needs resend. A future durable mail worker would handle retries.
7. **What did the stress test reveal?** The first burst exhausted the five-connection pool. A fair semaphore queues claim writers before transaction creation. Three permits leave capacity for other work. This JVM limit manages contention. The database constraint remains authoritative across replicas.
8. **What is the cost?** Point lookups and uniqueness checks use B-trees. Closing a report with R unresolved rivals updates R rows and appends R events. The timeline query grows with the history length. A Java virtual thread waiting at a barrier is inexpensive compared with an occupied JDBC connection.

**Exercise.** Run the claim test, then explain why the second approval is refused even if both browsers saw an active report. Predict the reservation, code and custody state after rollback. Compare your prediction with ClaimIT.explicitRollbackRestoresCodeAndRecovery.

## Phase 5 · Messaging and failure recovery

**English.** The person reporting a bag gets a saved report straight away. The system remembers that it owes them a comparison. If a worker stops, another delivery can finish the job.

**Hinglish.** Report aur job ek hi transaction mein save hote hain. Agar worker band ho gaya toh kaam pending rahega. Retry ke time purani report ka result nayi report ko overwrite nahi kar sakta.

**Technical walkthrough.** ReportService.save commits V5's trigger with the images and metadata. ProcessingJobs.claim leases a row. JobMessaging.publish confirms the send. worker/worker.py retrieves authorized public features and calls FastAPI. JobMessaging.consume validates the result. MatchService.apply and MatchStore replace derived rows in one transaction. Matches.tsx polls job state. Read [the sequence diagram](RABBITMQ.md).

1. **Why RabbitMQ here?** One worker accepts a task, performs a bounded operation and acknowledges it. Routing keys and dead letters suit this flow. Kafka's retained stream and partition replay are less useful when only the newest revision is wanted.
2. **Why an outbox?** A database commit and network send can fail independently. The SQL trigger commits the processing intent with the report. A publisher can send later. A single mutable job per report sacrifices history to keep supersession simple.
3. **What if a confirm is lost?** A durable queue can already contain the message when the publisher times out. Retrying is safe because results must match a current SENT event ID. This gives at-least-once delivery with idempotent database effects.
4. **What if a result arrives late?** The current report revision and event ID must both match. The consumer locks the report first, then the job. A later edit cancels or replaces that ID. A duplicate after DONE does no writes.
5. **How do retries avoid a busy loop?** PostgreSQL stores the due time in an indexed column. Claimers skip locked rows. Three waits total 21 seconds before the fourth attempt, plus scheduling, transport and computation time. Invalid envelopes go directly to dead letters. Broker outages use a separate delivery retry.
6. **Why prefetch one?** The CPU service has one inference slot. Limiting unacknowledged deliveries bounds memory and work stranded on one worker. The OS can restart the Python process independently. AMQP heartbeats detect broken TCP connections. A manual ack follows a confirmed result or a committed database outcome.
7. **What scales with the workload?** There is one current job per report. The partial B-tree supports ordered due-row retrieval with roughly logarithmic lookup plus rows examined under contention. Batches cap claims per tick. The cost of exact ranking remains in [the engine analysis](AI_MATCHING_ENGINE.md). Multiple application instances would need shared ranking coordination.

**Exercise.** Follow the recovery test in [the runbook](TESTING.md). Predict which IDs change on retry, refresh and edit. Explain why a broker acknowledgement alone cannot prove a database transaction committed.

## Phase 4 · Explaining a recommendation

**Simple English.** The same backpack might be called a rucksack by the finder. We compare meaning, photos, approximate places, times and shared details to put useful leads first.

**Hinglish.** Finder ne “rucksack” likha aur owner ne “backpack”. Model dono descriptions ka meaning compare karta hai. Photo missing ho toh baaki signals ka weight badhta hai. Final ownership alag se verify karni hogi.

**Technical walkthrough.** Open backend/src/main/java/com/lostlink/matching. MatchService.indexPending finds obsolete or absent vectors. EmbeddingClient calls ml-service/main.py over HTTP. Encoders in encoders.py reuse model weights across requests. MatchStore uses bound JDBC parameters and pgvector. Ranker returns immutable evidence records. MatchController.read gets the JWT subject and delivers ordered projections to frontend/src/reports/Matches.tsx. The UI displays component values separately from effective weights. See [calculation and complexity](AI_MATCHING_ENGINE.md).

1. **Why separate Python and Java?** Python owns PyTorch preprocessors and inference. Java owns the report transaction and permissions. A two-second connect timeout and twenty-second read timeout bound the encoder call. The scan can retry when the process recovers.
2. **What does normalization buy us?** Unit vectors make cosine equal to the dot product in the same space. MiniLM and OpenCLIP encode different meanings. Their dimensions and revisions are checked independently. We combine scalar scores.
3. **How do you handle absent photos?** Ranker removes the image weight and divides by the remaining total. At default weights, description then contributes 25/60 of the available weight. A missing image carries different information from two dissimilar images.
4. **How do you prevent stale results?** Network I/O finishes before TransactionTemplate starts. A row lock and version check reject late work. The trigger invalidates derivatives on edit. The composite key prevents duplicate pairs. Visibility is checked again during reads.
5. **How does candidate selection scale?** SQL UNION deduplicates four capped channels. A UUID map joins returned public projections in Java. With pool size K, Java processes at most 4K items. Exact visual retrieval can still compare 25 pairs per eligible report. Measure latency and recall before adding HNSW.
6. **Why serialize inference?** Each process holds model memory. One slot limits simultaneous tensor allocations and CPU contention. A second call can receive 503. The JVM monitor only coordinates threads inside one process. Multiple replicas need shared job coordination.
7. **Is a score of 0.98 a 98% ownership probability?** No. The weights are experimental. Identical stock photos can produce a high score. Evaluate retrieval on labelled examples grouped by physical item and measure recall@K and ranking quality separately from verification.

**Follow-up exercise.** Use two verified profiles to report a bag. Record the five component scores. Remove photos from one side, predict the four new weights and compare after reindexing. Close the found report and explain why the lost report loses its suggestion.

## Phase 3 · Reports, distance and photo access

**English.** Members see a rounded location and a description. The identifying note stays available only to the person who filed the report. When a report is withdrawn, its photos stop being available to other members.

**Hinglish.** Lost aur found reports ek hi table mein hain. Map par rounded location dikhti hai. Private note sirf report banane wala dekh sakta hai. Withdraw karte hi doosre users ka photo access band ho jaata hai.

**Request walkthrough.** frontend/src/reports/Editor.tsx sends JSON and images in one multipart request via session.ts. ReportController validates it. ReportService checks ownership, ImageCodec redraws photos and PhotoStore writes them to private storage. A TransactionTemplate commits report, note and links. ReportQueries returns a projection. AreaMap.tsx shows rounded coordinates. Python is not involved in this workflow.

1. **Why one table?** LOST and FOUND have the same location, title, category and editing rules. A constrained kind column avoids duplicate queries. Type-specific future behavior can refer to the same report ID.
2. **Can the second tab overwrite the first?** Editor keeps the version from the initial form. ReportService updates only when owner, ACTIVE status and version all match. A concurrent change yields 412. Follow-up — why check twice? The initial check avoids unnecessary uploads. The SQL condition prevents a race during upload.
3. **How does radius search work?** ReportQueries creates a WGS84 point with longitude first. A 5 km radius becomes 5000 metres. ST_DWithin can narrow candidates using GiST. ST_Distance orders nearby results. The calculation uses deliberately rounded coordinates. Verify actual plans before claiming performance.
4. **Can a database rollback remove an uploaded object?** No. The application stages an object row first. After a failed edit it remains unlinked, so the cleanup job can remove it later. This avoids holding a database connection during network I/O.
5. **Why re-encode before saving?** A MIME header alone does not establish content. Decode accepted formats, bound dimensions and redraw to strip embedded metadata. Pixel processing is approximately O(width × height). One synchronized decoder bounds concurrent heap use but reduces throughput.
6. **Why fetch via Java?** A permanent object address could bypass report visibility. A bearer-authorized fetch checks current access on every new request. It consumes application bandwidth. No server can revoke bytes already copied by a client.
7. **How does pagination avoid an extra count?** Fetch 13 rows, return up to 12 and use the extra row for hasMore. A UUID tie break makes equal timestamps deterministic. Large offsets still cost work. A cursor can improve deep pagination.
8. **What will matching consume?** Only eligible public fields and item photos. Exclude hidden notes, account photos, email and private proof. A nearby point is one ranking signal and never establishes ownership.

**Exercise.** Use two browser profiles. Publish a private note alongside a public description, then search for the note from the second account. Try searching the public text instead. Withdraw the report and reload the second profile. Explain which lookup enforces each result.

## Phase 2 · Identity and sessions

**Simple English.** A login gives the browser a short access token and a longer-lived cookie. When the browser replaces the cookie, the old value cannot be used again. A repeated value closes that login.

**Hinglish.** Login ke baad browser ko short-lived JWT aur HttpOnly cookie milti hai. Refresh par nayi cookie milti hai. Agar purani cookie dobara use hui, server poori login session family revoke kar deta hai.

**Technical walkthrough.** Follow frontend/src/AccountRoutes.tsx → session.ts → SecurityConfig → IdentityController → IdentityService → TokenStore under backend/src/main/java/com/lostlink/auth. Registration inserts users, user_roles and a token digest together. AccountMail runs after commit. Spring verifies bearer signatures, checks current account and family state, then loads role authorities. The ML service never sees identity credentials. See [the sequence diagram](SECURITY.md).

1. **Why keep a session table with JWTs?** A cryptographically valid token may belong to a suspended user. Database checks provide immediate revocation at the cost of indexed reads on protected calls. A fully stateless design delays that decision until expiry.
2. **What happens when two threads rotate the same cookie?** Both can find the ticket. A PostgreSQL row lock serializes the owner transactions. The conditional consume updates one row once. The second transaction sees reuse and revokes the successor. A partial unique index limits live successors. The Playwright race observed 200 and 401 and rejected both JWTs afterward.
3. **Why return Optional.empty on replay?** Throwing a runtime exception inside the transaction can roll back the revocation. Returning a value lets Spring commit before the controller emits 401. Follow-up — what if inserting a successor fails? The entire rotation rolls back, preserving the previous token.
4. **Why two hashing strategies?** BCrypt deliberately slows guesses against passwords. SecureRandom produces 32-byte opaque credentials, so an indexed SHA-256 digest provides lookup without retaining their plaintext. The primary-key B-tree costs roughly O(log n) per lookup. Retained history grows with rotations inside the seven-day window.
5. **How are CSRF and JavaScript access handled?** An HttpOnly cookie keeps the raw refresh credential outside JavaScript, but the browser still sends cookies automatically. Spring checks the anti-CSRF header and cookie. The browser holds the bearer token only in memory. Follow-up — can injected script still act as the user? Yes, so avoid untrusted HTML and use a deployment content security policy.
6. **Why can mail fail after registration?** SQL and SMTP have separate commit boundaries. After-commit delivery avoids emailing a rolled-back link. If SMTP fails the user can resend. A durable outbox is planned for reliable retries.
7. **What does the rate limiter guarantee?** A synchronized HashMap increments a per-peer, per-route counter in expected O(1) time. It caps tracked keys and clears each minute. JVM memory is process-local. A second replica would need shared coordination, and proxy traffic currently shares a peer.

**Exercise.** Sign in with one fictional account in two separate browser profiles. Sign out of one and reload the other. Then reset the password and reload both. Explain why logout affects one family while password reset revokes every family. Locate both revoke overloads in TokenStore.java.

## Phase 0 · Design

**Simple English.** Two people might claim the same wallet. Both deserve a review. Only one may collect it. The design separates suggestions, decisions and physical return.

**Hinglish.** Photo match se sirf suggestion milta hai. Wallet dene se pehle proof check karna hai. Agar do approvals ek saath aayein, database ek hi claim ko reserve karne dega.

**Technical walkthrough.** Follow [the planned state machines](LOW_LEVEL_DESIGN.md) and [ER diagram](DATABASE_DESIGN.md). A Java service transaction locks one report, evaluates the transition and persists a reservation with history. A second transaction waits and rechecks. A unique partial index protects the invariant even across application replicas. These are designs for later phases.

1. **Why separate Python?** Model dependencies and memory scale independently. The Java monolith retains a single transactional boundary. The cost is a fallible network call.
2. **Why avoid a Java synchronized block for approval?** A JVM monitor cannot serialize callers in another process. Row locks cover all database clients and release at transaction end. Follow-up question — what prevents deadlock? Acquire locks in consistent report-then-claim order and retry transient failures within a bound.
3. **Why relational storage?** A claim references a particular found report and actor. Foreign keys, uniqueness and atomic writes protect these relationships and history while PostGIS supports distance queries.
4. **How would you rank without photos?** Divide the observed weighted sum by the sum of observed weights. With only text 0.8 and location 0.6, the result is (0.25×0.8 + 0.15×0.6)/0.40 = 0.725. This illustrative score cannot prove ownership.
5. **How would you avoid an all-pairs scan?** Combine eligible spatial and vector neighbors in a hash set, expected O(n) time and O(n) space for n retrieved IDs. Maintain a size-k min-heap for O(n log k) selection and O(k) additional space. Measure recall lost during filtering.
6. **What if the broker fails after commit?** Store an outbox event atomically and publish later. Consumers persist a unique receipt with the business effect before acknowledging. Follow-up — why expect duplicates? A relay can crash after sending and before marking delivery.

**Exercise.** Draw two concurrent reviewers, pause both immediately before saving, then add a report lock. Predict the second HTTP result and name the database constraint that still protects the first approval.

## Phase 1 · Live connectivity

**Simple English.** Press Refresh. The browser asks Java to check its database and Python. Python can answer while no model is in memory. If Java cannot answer, the browser cannot infer whether those dependencies are healthy.

**Hinglish.** Refresh dabao. Nginx request Java ko bhejta hai. Java database mein dono extensions check karta hai aur Python se model count poochta hai. Zero ka matlab service chal rahi hai, model abhi load nahi hua.

**Technical walkthrough.** Start in frontend/src/App.tsx at refresh. Follow infrastructure/nginx/nginx.conf to backend/src/main/java/com/lostlink/status/StatusController.java and Connectivity.java. JdbcClient reads pg_extension, then RestClient calls ml-service/main.py. Jackson maps models_loaded to a Java record component. Snapshot serializes as JSON. React maps three service entries into a status display. The browser stores a fixed amount of status data. The checks cost two sequential downstream calls, and latency includes both waits. FastAPI uses a monotonic clock so wall-clock corrections cannot make uptime jump backward.

1. **Why use a record?** Snapshot is immutable and carries booleans plus a nullable Integer. Zero means empty registry, null means unavailable. A primitive int would obscure that distinction.
2. **What does Spring inject?** Constructor injection supplies JdbcClient, a configured RestClient.Builder and the environment-specific URL. The controller depends on the service. Tests can bind a mock HTTP adapter. Setting a new factory after binding discarded that adapter, so timeouts now live in application.yml.
3. **Can a healthy backend report ML unavailable?** Yes. Actuator readiness checks Java and SQL. The status representation also probes Python. A failed remote call sets ml false. If the entire request fails, App shows downstream states as unknown. Follow-up — why not retry forever? Waiting uses servlet threads, so use timeouts and explicit refresh.
4. **Why two database steps?** The Dockerfile installs binaries. V1 creates extension objects in the selected database. Flyway records the version and checksum. Editing a delivered file causes drift. Use another migration.
5. **Why does localhost differ across processes?** Containers have separate network namespaces. Java resolves ml through Compose DNS. The browser reaches a published loopback port and Nginx routes relative paths. This avoids a cross-origin browser request.
6. **Why does data survive a restart?** PostgreSQL stores its data directory in a named volume. The test compares the same migration timestamp across different database process start times. Follow-up — does this prove disaster recovery? No. Loss of the host still requires tested backups.
7. **How do you test the user experience?** MockMvc and Vitest force specific failures cheaply. Playwright checks rendered labels, refresh traffic, layout bounds and Swagger on real services. SQL probes exercise actual geographical and vector operators.

**Exercise.** With the stack running, run docker compose stop ml, refresh the page, predict the two remaining indicators, then run docker compose start ml. Wait for health and refresh again. Explain why zero and unavailable render differently.
