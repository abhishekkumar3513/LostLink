# Performance measurements

## Phase 10 · Local Apache JMeter 5.6.3 · 26 December 2026

Windows 11, i5-12500H, approximately 16 GB host RAM, Docker Desktop Linux containers, Java 21, two real CPU encoders and the optional monitoring pair active. A single verified fictional account uses two parallel JMeter threads through local Nginx. Each thread runs six iterations, creating one text-only found report in each iteration. The search checks the unique title and a 1 km radius, waits for asynchronous processing, reads the match endpoint and closes the report. No live users are involved.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/get-jmeter.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/load.ps1 -Users 2 -Rounds 6
```

The first six-report pilot produced 42 successful samples but included 7,102 ms of startup in its slowest catalog request. The final plan separates one client and script warmup per thread. The final run recorded 86 samples with zero failures, including two warmups. The other 84 samples spanned 5.784 seconds. All 12 measured reports reached DONE and closed. This gives approximately 2.07 completed report workflows per second over this short interval. The first and second runs left 18 closed fictional reports.

| JMeter sampler | Samples | Median ms | p95 ms |
|---|---:|---:|---:|
| Categories | 12 | 17 | 26 |
| Report creation | 12 | 35 | 246 |
| Keyword search | 12 | 21 | 44 |
| Radius search | 12 | 22 | 33 |
| Wait for processing | 12 | 562 | 1094 |
| Read recommendations | 12 | 20 | 29 |
| Close report | 12 | 23 | 290 |

Nearest-rank p95 is the maximum at this small sample size. Each JSR223 sample includes script work, HTTP and response checks. The processing wait starts after the searches and polls every 500 ms. It can include multiple HTTP requests. A recommendation read may have no eligible partner and does not time the vector calculation itself. See the separate retrieval benchmark and the [concurrent approval regression](TESTING.md). Use this as a reproducible local check, not a capacity estimate. The runner accepts 1–6 threads and 1–10 iterations. Run it on an idle local stack with fictional data. JMeter logs and CSV output are kept in ignored .local.

## Phase 9 · 26 December 2026

Windows 11, Intel Core i5-12500H, approximately 16 GB host RAM. Docker Desktop reported 16 CPUs and 6,211,399,680 bytes of VM memory. PostgreSQL 16, PostGIS 3.7.0, pgvector 1.0.0, Redis 7 Alpine. Local development conditions with shared CPU and memory. Measurements describe a fixture and a small catalog. They do not predict production throughput.

## Retrieval

```powershell
Get-Content scripts/retrieval.sql | docker compose exec -T postgres psql -X -U postgres -d lostlink -v ON_ERROR_STOP=1
```

A seeded temporary table holds 10,000 synthetic report-like rows with two balanced kinds, random 384-dimensional vectors and geography points within one degree of a reference corner. All writes roll back. The benchmark isolates retrieval primitives. It excludes images, membership checks, joins, RabbitMQ, inference and network response delivery. Each time is a single EXPLAIN ANALYZE execution, including PostgreSQL JIT where chosen. The baseline was run before applying V9.

| Operation | Execution | Observed plan or quality |
|---|---:|---|
| 1 km corridor, unindexed | 133.538 ms | Sequential scan, 23 hits |
| Same corridor, GiST | 0.998 ms | Bitmap index scan, 58 candidates and 23 hits |
| Exact cosine top 10, 30 probes | 326.761 ms | Opposite kind, 5,000 vectors per probe, exact reference |
| HNSW cosine top 10, 30 probes | 332.728 ms | ef_search 80, 239/300 exact neighbors retrieved |

The timing includes 116.266 ms of JIT on the exact vector batch and 149.725 ms on the HNSW batch. Index creation and warmup are excluded. Order, warm pages, JIT and HNSW construction randomness matter. The 79.67% neighbor recall measures overlap with exact retrieval after kind filtering. It is distinct from supervised recall on labeled pairs. No deployed ANN index is justified by this run.

V3's GiST can prefilter the corridor by bounding boxes. ST_DWithin checks the actual distance and ST_Distance orders survivors. Broad routes can still scan most rows. V9 adds partial active feed indexes for kind and organization in newest-first order. The matching query lets PostgreSQL inline the eligible CTE so radius predicates can reach the indexed table. This trades repeated eligibility work for predicate pushdown. The existing category and geography indexes remain. No speedup is asserted for the full application query.

Exact dense vector scoring costs O(Nd) for N eligible vectors of dimension d plus bounded top-K selection. HNSW trades graph build cost, memory and imperfect post-filter recall for potentially fewer distance computations. A fixed number of candidates per signal bounds Java reranking, while database work still depends on collection size. Revisit with real distributions and larger filtered cohorts before changing the retrieval strategy.

## Category endpoint

CategoryCacheIT compared the same 16 public categories through two standalone Spring MockMvc controllers against real PostgreSQL and Redis. Each path ran 20 warmups then 100 measured requests, alternating first position. The test checks byte-equivalent bodies and all 120 Redis hits. This excludes HTTP transport, authentication and browser rendering. Figures use nearest-rank median and p95.

| Path | Median | p95 | Category SQL reads during 100 measured requests |
|---|---:|---:|---:|
| Direct SQL | 3.641 ms | 5.217 ms | 100 |
| Warm Redis | 4.425 ms | 6.976 ms | 0 |

The cache removed catalog queries but was slower here. There is no evidence for extending it to personal or authorization-dependent data. Set CATALOG_TTL=0s to favor direct reads on this workload. See [Redis](REDIS.md) and [offline ranking results](ML_TRAINING.md).
