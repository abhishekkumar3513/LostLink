ALTER TABLE item_reports DROP CONSTRAINT item_reports_status_check,
    ADD CONSTRAINT item_reports_lifecycle CHECK (status IN ('ACTIVE','CLOSED','WITHDRAWN','RECOVERED')
        OR (kind='FOUND' AND status='RESERVED')),
    ADD UNIQUE(id,kind);

CREATE TABLE claims (
    id uuid PRIMARY KEY,
    found_id uuid NOT NULL,
    kind varchar(5) NOT NULL DEFAULT 'FOUND' CHECK (kind='FOUND'),
    FOREIGN KEY(found_id,kind) REFERENCES item_reports(id,kind),
    claimant_id uuid NOT NULL REFERENCES users,
    lost_id uuid REFERENCES item_reports,
    lost_version bigint,
    identifying_details varchar(1200) NOT NULL,
    answer varchar(800) NOT NULL,
    proof_id uuid UNIQUE REFERENCES media_objects,
    status text NOT NULL DEFAULT 'SUBMITTED' CHECK(status IN
        ('SUBMITTED','UNDER_REVIEW','APPROVED','DISPUTED','REJECTED','WITHDRAWN','COMPLETED')),
    reserved boolean NOT NULL DEFAULT false,
    CHECK (status='DISPUTED' OR reserved=(status IN ('APPROVED','COMPLETED'))),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(id,found_id)
);
CREATE UNIQUE INDEX one_reservation ON claims(found_id) WHERE reserved;
CREATE UNIQUE INDEX one_live_claim ON claims(found_id,claimant_id) WHERE status NOT IN ('WITHDRAWN','REJECTED');
CREATE INDEX claims_by_member ON claims(claimant_id,created_at DESC);
CREATE INDEX claims_by_report ON claims(found_id,created_at DESC);

CREATE TABLE claim_history (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    claim_id uuid NOT NULL REFERENCES claims,
    actor uuid NOT NULL REFERENCES users,
    event text NOT NULL,
    happened_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX claim_timeline ON claim_history(claim_id,seq);
CREATE TABLE custody_events (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    found_id uuid NOT NULL REFERENCES item_reports,
    actor uuid NOT NULL REFERENCES users,
    event text NOT NULL CHECK(event IN ('FOUND','REPORTED','RESERVED','RELEASED','RETURNED')),
    happened_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX custody_timeline ON custody_events(found_id,seq);
CREATE UNIQUE INDEX one_return ON custody_events(found_id) WHERE event='RETURNED';

CREATE TABLE handover_codes (
    claim_id uuid PRIMARY KEY REFERENCES claims,
    digest bytea NOT NULL,
    nonce uuid NOT NULL,
    issued_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    expires_at timestamptz NOT NULL,
    attempts int NOT NULL DEFAULT 0 CHECK(attempts BETWEEN 0 AND 5),
    used_at timestamptz
);
CREATE TABLE recoveries (
    id uuid PRIMARY KEY,
    found_id uuid UNIQUE NOT NULL,
    claim_id uuid UNIQUE NOT NULL,
    lost_id uuid UNIQUE REFERENCES item_reports,
    confirmed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    FOREIGN KEY(claim_id,found_id) REFERENCES claims(id,found_id)
);
CREATE TABLE claim_requests (
    actor uuid REFERENCES users,
    request_key uuid,
    fingerprint bytea NOT NULL,
    claim_id uuid NOT NULL REFERENCES claims,
    outcome text NOT NULL,
    PRIMARY KEY(actor,request_key)
);

CREATE FUNCTION found_custody() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='INSERT' THEN
        INSERT INTO custody_events(found_id,actor,event,happened_at)
        VALUES (NEW.id,NEW.owner_id,'FOUND',NEW.occurred_at),(NEW.id,NEW.owner_id,'REPORTED',NEW.created_at);
    ELSIF NEW.status IN ('WITHDRAWN','CLOSED','RECOVERED') THEN
        WITH rivals AS (
            UPDATE claims SET status='REJECTED',version=version+1
            WHERE found_id=NEW.id AND status IN ('SUBMITTED','UNDER_REVIEW','DISPUTED') AND NOT reserved
            RETURNING id
        )
        INSERT INTO claim_history(claim_id,actor,event)
        SELECT id,NEW.owner_id,'REPORT_'||NEW.status FROM rivals;
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER record_found AFTER INSERT OR UPDATE OF status ON item_reports
FOR EACH ROW WHEN (NEW.kind='FOUND') EXECUTE FUNCTION found_custody();
INSERT INTO custody_events(found_id,actor,event,happened_at)
SELECT id,owner_id,'FOUND',occurred_at FROM item_reports WHERE kind='FOUND'
UNION ALL SELECT id,owner_id,'REPORTED',created_at FROM item_reports WHERE kind='FOUND';

GRANT SELECT,INSERT,UPDATE ON claims,handover_codes TO lostlink_app;
GRANT SELECT,INSERT ON claim_history,custody_events,recoveries,claim_requests TO lostlink_app;
