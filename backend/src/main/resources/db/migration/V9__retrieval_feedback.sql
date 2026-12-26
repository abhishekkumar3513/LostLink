-- Newest public reports by kind. Preserve V3 GiST for radius and corridor searches.
CREATE INDEX active_feed_kind ON item_reports(kind, created_at DESC, id) WHERE status='ACTIVE';
CREATE INDEX active_feed_team ON item_reports(org, created_at DESC, id) WHERE status='ACTIVE' AND org IS NOT NULL;

-- Numeric features only. Persist before reservation invalidates the live ranking.
CREATE VIEW ranking_features AS
SELECT m.lost_id,m.found_id,l.version lost_version,f.version found_version,
       jsonb_build_object('image',m.evidence#>'{components,image}','text',m.evidence#>'{components,text}',
        'distance',m.evidence->'distanceKm','hours',m.evidence->'elapsedHours',
        'attributes',m.evidence#>'{components,attributes}','category',(l.category=f.category)::int,
        'brand',(nullif(lower(l.brand),'')=nullif(lower(f.brand),''))::int,
        'colour',(nullif(lower(l.colour),'')=nullif(lower(f.colour),''))::int) features
FROM match_results m JOIN item_reports l ON l.id=m.lost_id JOIN item_reports f ON f.id=m.found_id
JOIN users a ON a.id=l.owner_id JOIN users b ON b.id=f.owner_id
WHERE l.status='ACTIVE' AND f.status='ACTIVE' AND NOT a.suspended AND NOT b.suspended
AND matching_allowed(l.org,f.org);

CREATE TABLE match_feedback (
    lost_id uuid REFERENCES item_reports, found_id uuid REFERENCES item_reports,
    lost_version bigint NOT NULL, found_version bigint NOT NULL,
    actor uuid REFERENCES users, confirmed boolean NOT NULL,
    features jsonb NOT NULL, recorded_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(lost_id,found_id,lost_version,found_version,actor)
);
ALTER TABLE claims ADD COLUMN ranking_snapshot jsonb;
CREATE FUNCTION capture_ranking() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.lost_id IS NOT NULL THEN
        SELECT features INTO NEW.ranking_snapshot FROM ranking_features
        WHERE lost_id=NEW.lost_id AND found_id=NEW.found_id AND lost_version=NEW.lost_version;
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER capture_before_reservation BEFORE INSERT ON claims FOR EACH ROW EXECUTE FUNCTION capture_ranking();

-- Conflicting votes require review. A linked verified return takes priority.
CREATE VIEW training_pairs AS
SELECT x.lost_id,x.found_id,c.ranking_snapshot features,1 label,'recovery' origin
FROM recoveries x JOIN claims c ON c.id=x.claim_id
WHERE x.lost_id IS NOT NULL AND c.ranking_snapshot IS NOT NULL
UNION ALL
SELECT v.lost_id,v.found_id,(array_agg(features ORDER BY recorded_at DESC,actor))[1],
       bool_and(confirmed)::int,'vote'
FROM match_feedback v
WHERE NOT EXISTS (SELECT FROM recoveries x WHERE x.lost_id=v.lost_id AND x.found_id=v.found_id)
GROUP BY v.lost_id,v.found_id HAVING bool_and(confirmed)=bool_or(confirmed);

GRANT SELECT ON ranking_features,training_pairs TO lostlink_app;
GRANT SELECT,INSERT,UPDATE ON match_feedback TO lostlink_app;
