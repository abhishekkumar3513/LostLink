-- Disposable, seeded fixture. No production rows or trigger side effects.
BEGIN;
SELECT setseed(0.41);
CREATE TEMP TABLE bench AS
SELECT i id, i%2 kind,
 ST_SetSRID(ST_MakePoint(77+random(),12+random()),4326)::geography loc,
 ARRAY(SELECT (random()-0.5+i*0)::real FROM generate_series(1,384))::vector(384) v
FROM generate_series(1,10000) i;
ANALYZE bench;
CREATE TEMP TABLE probes AS SELECT * FROM bench WHERE id<=30;
CREATE TEMP TABLE truth AS
 SELECT p.id, ARRAY(SELECT b.id FROM bench b WHERE b.kind<>p.kind ORDER BY b.v <=> p.v LIMIT 10) ids FROM probes p;
\echo exact
EXPLAIN (ANALYZE,BUFFERS) SELECT p.id, ARRAY(SELECT b.id FROM bench b WHERE b.kind<>p.kind ORDER BY b.v <=> p.v LIMIT 10) FROM probes p;
\echo corridor_scan
EXPLAIN (ANALYZE,BUFFERS) SELECT count(*) FROM bench WHERE ST_DWithin(loc,'LINESTRING(77.45 12.5,77.55 12.55)'::geography,1000);
CREATE INDEX bench_geo ON bench USING gist(loc);
\echo corridor_index
EXPLAIN (ANALYZE,BUFFERS) SELECT count(*) FROM bench WHERE ST_DWithin(loc,'LINESTRING(77.45 12.5,77.55 12.55)'::geography,1000);
SET LOCAL max_parallel_maintenance_workers=0;
CREATE INDEX bench_ann ON bench USING hnsw(v vector_cosine_ops);
SET LOCAL hnsw.ef_search=80;
\echo approximate
EXPLAIN (ANALYZE,BUFFERS) SELECT p.id, ARRAY(SELECT b.id FROM bench b WHERE b.kind<>p.kind ORDER BY b.v <=> p.v LIMIT 10) FROM probes p;
WITH ann AS MATERIALIZED (
 SELECT p.id, ARRAY(SELECT b.id FROM bench b WHERE b.kind<>p.kind ORDER BY b.v <=> p.v LIMIT 10) ids FROM probes p
)
SELECT count(*) FILTER(WHERE neighbor=ANY(t.ids))/300.0 recall_at_10
FROM ann a JOIN truth t USING(id) CROSS JOIN LATERAL unnest(a.ids) neighbor;
ROLLBACK;
