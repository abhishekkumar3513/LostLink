# LostLink interview rehearsal

## One minute

Imagine you left a blue backpack at the library. Someone found a navy bag near the reading room. Searching for your exact words could miss it. LostLink compares text, photos, location and time, then explains why that report might be relevant.

I built the backend in Java and Spring Boot. A Python worker handles image and text inference asynchronously. The interesting part was what happens when two people recognize the same bag. The finder reviews private evidence, and PostgreSQL allows only one reservation. A one-time code records the actual handover.

I tested that boundary with 100 competing decisions and verified one winner. I also compared ranking methods on simulated data. The weighted approach stays live while real-world quality remains an open question.

## Two minutes

I’ll follow one report through LostLink. A verified member uploads a photo and describes a bag. Spring takes ownership information from the authenticated account. It keeps private details separate, and it checks visibility again when somebody fetches a photo.

I wanted report submission to survive a slow model. PostgreSQL commits the report and a processing job together. A publisher sends a small request through RabbitMQ. A Python worker retrieves eligible inputs and calls FastAPI for text and image embeddings. When a result arrives, Spring checks the report version and job identity under lock. That protects against an edit while the worker was busy.

PostGIS and pgvector help narrow the search. I combine the strongest photo similarity with text, distance, attributes and timing. Missing inputs change the available weights. A user can see the reasons and submit a claim privately.

Two claims for one bag have different IDs, so locking each claim independently leaves a race. Both approvals lock the same found report first. A partial unique index also enforces a single reservation. At handover, the finder checks a short-lived code. The successful transaction creates a recovery and closes competing claims.

One experiment changed my design choice. Across 30 local probes, approximate search retrieved only 239 of 300 exact neighbors and took slightly longer. I kept exact search and would repeat that experiment on a larger, representative collection before switching.

## Practice questions

### Java

**1. When would you use a record?** For an immutable command or result with value equality. A record holding a mutable list still needs a defensive copy. Keep entity lifecycle and lazy associations outside the response contract.

**2. Why can't a semaphore enforce one winner?** It limits concurrent work within a JVM. Two processes have different permits and two allowed requests can still conflict. The shared database enforces the invariant.

### Spring Boot

**3. Where does the transaction start?** Put the business operation behind a service boundary so authorization, locked reads, state transitions and history share one commit. In proxy-based declarative transactions, a direct call to another method on the same object bypasses proxy interception.

**4. Why check sessions after validating a JWT?** A signature authenticates the issued claims. The account may have been disabled or its session family revoked since issuance. The live check closes that gap for requests and messaging.

### DBMS

**5. Why a partial unique index?** Multiple people must be able to apply. Uniqueness on the found ID only where reserved allows pending claims to coexist. A completed claim retains its reservation.

**6. Why take the report lock first?** Two approvals can lock different claim rows concurrently. The report is their shared point of contention. A consistent lock order also reduces deadlock risk. For a desk operation, lock the organization before its report.

### System design

**7. Where would you scale first?** Measure queue age, processing failures, database latency and inference time separately. If inference dominates, benchmark extra workers against CPU and model capacity. Multiple Spring replicas also need coordinated WebSocket delivery and throttling.

**8. What happens if Redis fails?** Category reads fall back to SQL. After a category change, evict after commit. A short TTL bounds stale entries. Keep membership, proof and personalized matches out of this cache.

### Machine learning

**9. Why separate image and text similarity?** MiniLM text and OpenCLIP image vectors occupy different spaces. Compute cosine similarity within each space, then combine scalar signals. Without photos, redistribute weight across the available evidence.

**10. What does Recall@3 mean here?** Each simulated test query has twelve candidates with one positive. The weighted system put that positive in the first three for 108 of 116 queries. MRR also distinguishes first from third place by averaging reciprocal ranks.

**11. Why keep the weighted ranker?** In the [recorded synthetic split](benchmarks/phase9-synthetic.json), Recall@3 was 0.6897 for text, 0.4569 for image, 0.9310 weighted, 0.9569 logistic and 0.9741 forest. Weighted MRR was 0.7869 and forest MRR 0.9141. A model can learn the generator's patterns. Collect reviewed examples, group by physical object across splits and test retrieval misses as well as ranking before changing production policy.

### Docker

**12. Why can the UI load before matches work?** Nginx can serve static assets while model weights are loading. Check the proxied status for two encoders and ready inference before rehearsal. Compose health alone cannot guarantee a successful prediction.

**13. What survives a container replacement?** Named volumes hold SQL, private objects, model weights and broker data. Redis can be rebuilt. A persistent volume alone provides no proof that disaster recovery works.

### RabbitMQ

**14. Why use an outbox if the broker is durable?** A crash between a SQL commit and a broker publish can lose work. The job is committed with the report and can be leased later. Publisher confirms address a separate boundary between publisher and broker.

**15. What if Spring crashes after commit but before acknowledgement?** Expect redelivery. Under lock, recognize that the event has already been applied or superseded. Finish without writing duplicate results and then acknowledge.

### Project-specific follow-ups

**16. Can an administrator read proof to settle a dispute?** Administration alone grants no access to participant evidence. A dispute over an approval freezes verification while preserving the reservation.

**17. Why can a match disappear?** Report visibility or organization consent can change after scoring. Recheck eligibility on delivery, even for stored pairs.

**18. Does the cache make the catalog faster?** The measured warm median was 4.425 ms versus 3.641 ms for direct SQL. Warm reads avoided catalog SQL but added overhead on this machine. Evaluate database load and tail latency separately.

**19. How would you explain 97.4% to a recruiter?** It is the fraction of simulated queries where the offline forest placed the known candidate in the top three. Real recovery success would need independently verified outcomes and a defined population.

## Challenges and actual fixes

| Problem | Decision and evidence |
|---|---|
| A rejected handover could lose its failed-attempt update on rollback | Return a failure outcome through the transaction so the counter commits. [Claim logic](../backend/src/main/java/com/lostlink/claim/ClaimService.java) |
| Delayed worker responses could revive obsolete data | Validate event identity and report version under lock before writing derived data. [Messaging](RABBITMQ.md) |
| The first load pilot included a 7,102 ms startup sample | Retain the pilot, separate two warmups and report 84 measured samples with the workload. [Timings](PERFORMANCE.md) |
| OneDrive reparse points interrupted build-context transfer | Stage a clean context with the [local build script](../scripts/build-local.ps1). Preserve persistent volumes. |

## Exercise

Draw a timeline where a worker reads report version 3, the finder edits to version 4, two approvals arrive, then the old result is redelivered. Mark the first point where each stale operation can be detected. Explain what survives a restart.

**Answer check** — The version and current event guard discard the old result. Approval decisions serialize on the found row and recheck eligibility. At most one reservation can commit. A replayed request uses its receipt, and a wrong code commits its attempt count. Durable SQL state survives an application restart.

[Detailed walkthrough](PROJECT_OVERVIEW.md) · [Phase-by-phase interview practice](INTERVIEW_PREPARATION.md) · [Demo](DEMO.md)
