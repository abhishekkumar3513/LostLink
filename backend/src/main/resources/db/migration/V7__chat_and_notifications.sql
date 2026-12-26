-- A claim already identifies the two participants. Never accept a recipient from the browser.
CREATE TABLE chat_messages (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    claim_id uuid NOT NULL REFERENCES claims,
    sender_id uuid NOT NULL REFERENCES users,
    client_id uuid NOT NULL,
    body varchar(2000) NOT NULL CHECK(length(btrim(body))>0),
    sent_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    read_at timestamptz,
    UNIQUE(sender_id,client_id)
);
CREATE INDEX chat_by_claim ON chat_messages(claim_id,id DESC);
CREATE INDEX chat_unread ON chat_messages(claim_id,sender_id,id) WHERE read_at IS NULL;
CREATE TABLE chat_blocks (
    actor uuid REFERENCES users,
    blocked uuid REFERENCES users,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(actor,blocked), CHECK(actor<>blocked)
);
CREATE TABLE conversation_reports (
    claim_id uuid REFERENCES claims,
    actor uuid REFERENCES users,
    reason varchar(500) NOT NULL CHECK(length(btrim(reason))>=3),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(claim_id,actor)
);
CREATE TABLE notification_preferences (
    member uuid PRIMARY KEY REFERENCES users,
    claims boolean NOT NULL DEFAULT true,
    messages boolean NOT NULL DEFAULT false,
    reminders boolean NOT NULL DEFAULT true
);
CREATE TABLE notifications (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member uuid NOT NULL REFERENCES users,
    kind text NOT NULL CHECK(kind IN ('MATCH','SUBMITTED','UNDER_REVIEW','APPROVED','REJECTED','DISPUTED',
        'WITHDRAWN','CODE_SENT','COMPLETED','MESSAGE','EXPIRING','EXPIRED')),
    target uuid NOT NULL,
    dedup text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    read_at timestamptz,
    delivery text NOT NULL DEFAULT 'PENDING'
        CHECK(delivery IN ('PENDING','LEASED','SENT','SKIPPED','FAILED')),
    due_at timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    UNIQUE(member,dedup)
);
CREATE INDEX notifications_inbox ON notifications(member,id DESC);
CREATE INDEX notification_due ON notifications(due_at) WHERE delivery IN ('PENDING','LEASED');
ALTER TABLE item_reports ADD COLUMN expires_at timestamptz;
CREATE INDEX report_expiry ON item_reports(expires_at) WHERE status='ACTIVE' AND expires_at IS NOT NULL;

CREATE FUNCTION claim_alert() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    claimant uuid;
    finder uuid;
    category text;
BEGIN
    category := CASE WHEN NEW.event LIKE 'REPORT_%' THEN 'REJECTED' ELSE NEW.event END;
    IF category NOT IN ('SUBMITTED','UNDER_REVIEW','APPROVED','REJECTED','DISPUTED',
        'WITHDRAWN','CODE_SENT','COMPLETED') THEN RETURN NEW; END IF;
    SELECT c.claimant_id,r.owner_id INTO claimant,finder FROM claims c JOIN item_reports r
        ON r.id=c.found_id WHERE c.id=NEW.claim_id;
    INSERT INTO notifications(member,kind,target,dedup)
        VALUES (CASE WHEN category='CODE_SENT' OR NEW.actor=finder THEN claimant ELSE finder END,
                category,NEW.claim_id,'claim:'||NEW.seq);
    IF category='COMPLETED' THEN
        INSERT INTO notifications(member,kind,target,dedup)
            VALUES(finder,category,NEW.claim_id,'claim:'||NEW.seq);
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER notify_claim AFTER INSERT ON claim_history FOR EACH ROW EXECUTE FUNCTION claim_alert();

GRANT SELECT,INSERT ON chat_messages,conversation_reports TO lostlink_app;
GRANT UPDATE(read_at) ON chat_messages TO lostlink_app;
GRANT SELECT,INSERT,DELETE ON chat_blocks TO lostlink_app;
GRANT SELECT,INSERT,UPDATE ON notifications,notification_preferences TO lostlink_app;
