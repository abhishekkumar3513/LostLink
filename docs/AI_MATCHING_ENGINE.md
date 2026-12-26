# How LostLink recommends a report

Phase 9 keeps weighted scoring and exact cosine retrieval live. See [retrieval benchmarks](PERFORMANCE.md) and [offline supervised comparison](ML_TRAINING.md). Feedback records a label for review. No vote automatically accepts a claim.

An owner can compare an active report with reports of the opposite kind by other members. A suggestion gives the owner a lead. The score never changes custody or authorizes access to private evidence.

```mermaid
sequenceDiagram
    participant A as Spring MatchService
    participant D as PostgreSQL
    participant S as MinIO
    participant M as FastAPI
    participant B as Owner browser
    A->>D: Claim due transactional job
    Note over A,M: RabbitMQ worker requests live inputs from Spring
    A->>S: Read only linked report JPEGs after permission checks
    A->>M: Worker forwards public text and zero to five photos
    M-->>A: Worker publishes normalized vectors and revisions via RabbitMQ
    A->>D: Lock current report and check version
    A->>D: Replace vectors and retrieve eligible candidates
    D-->>A: Cosines and distance in kilometres
    A->>D: Save one scored row per pair and commit
    B->>A: GET matches with bearer token
    A->>D: Check ownership, visibility, versions and rank
    A-->>B: Public items, components, weights and reasons
```

## Models and resources

[MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2) uses Apache-2.0. [OpenCLIP ViT-B-32 LAION](https://huggingface.co/laion/CLIP-ViT-B-32-laion2B-s34B-b79K) lists MIT. Preserve applicable license notices when distributing assets. The repository contains download code. Weights stay on a local named volume. See ml-service/cache_models.py for exact revisions and SHA-256 values. Small configuration files are pinned to the revisions and checked for presence. Downloads use temporary files, retries and atomic replacement. Startup verifies both weight hashes.

Each process loads a local SentenceTransformer and the visual tower from OpenCLIP safetensors once. The CPU image uses two CPU cores and a 2200m memory limit. One inference runs at a time. The model files occupy roughly 0.7 GB before Python and Docker layers. GPU operation would need CUDA-compatible libraries and device access and was not tested. Startup can take minutes on a fresh cache. Health distinguishes loading, disabled, failed and ready. A cache failure requires checking network and disk and restarting ml. Report creation remains available.

The real probe before V4 measured 384 text dimensions with norm 1.0000000312 and 512 image dimensions with norm 1.0000000262. The Java client validates cardinality, revisions, dimensions, finite values and squared norms within 0.001 of one. Compare only vectors of the same type and revision. For a dimension change, run the probe on a separate cache first, add a new Flyway migration and update the client and tests together.

## Inputs and retrieval

EmbeddingClient.description joins title, category, subcategory, colour, brand, model, public attributes and description. The model can truncate long descriptions. A blank optional field adds no information. The report API requires a title, description, category, date and approximate location. No private notes, area, coordinates, user IDs, contact fields or profile photos go to inference. Members should keep identifying details out of public text and photos.

PhotoStore reads the processed JPEGs. Python rejects invalid JPEGs and dimensions above 1600, converts to RGB and applies the pretrained transform for 224-pixel inputs. Each photo gets a separate unit vector. The maximum cosine across up to 25 photo pairs tolerates different angles and unrelated extra photos. A single generic image can also inflate the result.

MatchStore.candidates filters for active opposite reports, different owners, current model and policy, and unsuspended members. It takes up to MATCH_POOL rows from each channel and uses SQL UNION to deduplicate IDs.

* Lowest pgvector cosine distance between descriptions.
* Lowest cosine distance for each report's best photo pair.
* Same category ordered by absolute event time difference.
* Nearest within MATCH_DISTANCE_KM using ST_DWithin on approximate geography. Longitude comes first in the point. PostGIS returns metres.

Only the union receives all five scores. The default pool of 50 bounds Java reranking to 200 per refresh. Exact SQL still scans eligible vectors. At N candidates, with P and Q photos on either side, vector work scales as O(N × (384 + P × Q × 512)). The materialized candidate set can require O(N) space. V3 supplies a GiST location index, though the CTE may lead to a scan. Use EXPLAIN ANALYZE on representative data before changing indexes. HNSW would spend memory and trade some recall for speed. Compare recall@K against exact retrieval with the same filters and measure latency and build cost in Phase 9.

## Ranking and configuration

Change the following keys in .env and run `docker compose up -d --wait`. Defaults are experimental. RankingPolicy validates values on startup. The text weight stays positive as every indexed report has text.

| Variable | Default | Component |
|---|---:|---|
| MATCH_IMAGE | 0.40 | Best photo cosine clipped to [0,1] |
| MATCH_TEXT | 0.25 | Text cosine clipped to [0,1] |
| MATCH_LOCATION | 0.15 | exp(−km / MATCH_DISTANCE_KM), default 5 km |
| MATCH_ATTRIBUTES | 0.10 | Fraction equal among available category, subcategory, brand, model, colour and physical attributes |
| MATCH_TIME | 0.10 | exp(−absolute hours / (24 × MATCH_DAYS)), default 7 days |
| MATCH_THRESHOLD | 0.48 | Minimum score for display |
| MATCH_TOP_K | 10 | Display limit from 1 to 50 |
| MATCH_POOL | 50 | Limit per retrieval channel from 1 to 250 |

Ranker normalizes strings using NFKC, lower case and punctuation removal. Free-form physical attributes count as a single value. Loss and discovery use instants. Discovery over six hours before loss multiplies the time signal by 0.35 to allow uncertain dates. Missing signals have zero effective weight. Divide the weighted sum by the available weight sum. For example, without photos, text 0.8, distance score 1, attributes 1 and time 1 yield (0.20 + 0.15 + 0.10 + 0.10) / 0.60 ≈ 0.917. This number orders suggestions. No labelled accuracy evaluation has been performed.

## Freshness and failure

The [V5 outbox and worker](RABBITMQ.md) drive inference. Manual refresh queues regeneration. Changing the scoring policy or model revision causes reconciliation. Threshold and top K apply at read time. Edits and closures invalidate vectors and dependent pairs in the same transaction. The consumer checks the revision and active job. A missing photo object blocks encoding until repaired or edited. After four failed attempts the job needs a fresh request. Saved results can remain visible while inference is down.

Candidate pools are bounded and may differ by direction. Rebuilding one report replaces its old pairs. With large collections a suggestion can drop out of a pool. On this small local installation one JVM serializes ranking writers. There is no labelled training set, ownership decision, organization scope or notification delivery in this feature.
