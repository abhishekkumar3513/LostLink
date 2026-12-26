-- The current job doubles as a compact transactional outbox. One live generation per report.
CREATE TABLE processing_jobs (
    report_id uuid PRIMARY KEY REFERENCES item_reports ON DELETE CASCADE,
    report_version bigint NOT NULL,
    correlation_id uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    event_id uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    state text NOT NULL DEFAULT 'QUEUED' CHECK(state IN ('QUEUED','SENT','RETRY','DONE','FAILED','CANCELLED')),
    attempt integer NOT NULL DEFAULT 1 CHECK(attempt BETWEEN 1 AND 4),
    created_at timestamptz NOT NULL DEFAULT now(),
    due_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    failure text
);
CREATE INDEX jobs_due ON processing_jobs(due_at) WHERE state IN ('QUEUED','RETRY','SENT');
GRANT SELECT,INSERT,UPDATE ON processing_jobs TO lostlink_app;

CREATE FUNCTION enqueue_processing_job() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status='ACTIVE' THEN
        INSERT INTO processing_jobs(report_id,report_version) VALUES (NEW.id,NEW.version)
        ON CONFLICT(report_id) DO UPDATE SET report_version=NEW.version,
            correlation_id=DEFAULT,event_id=DEFAULT,state='QUEUED',attempt=1,created_at=now(),
            due_at=now(),updated_at=now(),failure=NULL;
    ELSE
        UPDATE processing_jobs SET state='CANCELLED',updated_at=now() WHERE report_id=NEW.id;
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER enqueue_report AFTER INSERT OR UPDATE OF version,status ON item_reports
FOR EACH ROW EXECUTE FUNCTION enqueue_processing_job();

INSERT INTO processing_jobs(report_id,report_version,state)
SELECT r.id,r.version,CASE WHEN e.report_id IS NULL THEN 'QUEUED' ELSE 'DONE' END
FROM item_reports r LEFT JOIN report_embeddings e ON e.report_id=r.id WHERE r.status='ACTIVE';
