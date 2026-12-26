CREATE TABLE report_embeddings (
    report_id uuid PRIMARY KEY REFERENCES item_reports ON DELETE CASCADE,
    report_version bigint NOT NULL,
    text_model text NOT NULL,
    image_model text NOT NULL,
    policy text NOT NULL,
    text_embedding vector(384) NOT NULL,
    encoded_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE image_embeddings (
    report_id uuid REFERENCES report_embeddings ON DELETE CASCADE,
    photo_id uuid REFERENCES item_images(photo_id) ON DELETE CASCADE,
    embedding vector(512) NOT NULL,
    PRIMARY KEY(report_id,photo_id)
);
CREATE TABLE match_results (
    lost_id uuid REFERENCES report_embeddings ON DELETE CASCADE,
    found_id uuid REFERENCES report_embeddings ON DELETE CASCADE,
    score double precision NOT NULL CHECK (score BETWEEN 0 AND 1),
    evidence jsonb NOT NULL,
    scored_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(lost_id,found_id),
    CHECK (lost_id <> found_id)
);
CREATE INDEX matches_by_found ON match_results(found_id,score DESC,lost_id);
CREATE INDEX matches_by_lost ON match_results(lost_id,score DESC,found_id);
GRANT SELECT,INSERT,UPDATE,DELETE ON report_embeddings,image_embeddings,match_results TO lostlink_app;

CREATE FUNCTION invalidate_report_embedding() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM report_embeddings WHERE report_id=NEW.id;
    RETURN NEW;
END
$$;
CREATE TRIGGER invalidate_matches AFTER UPDATE ON item_reports FOR EACH ROW
WHEN (OLD.version IS DISTINCT FROM NEW.version OR OLD.status IS DISTINCT FROM NEW.status)
EXECUTE FUNCTION invalidate_report_embedding();
