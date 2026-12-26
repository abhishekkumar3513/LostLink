CREATE TABLE organizations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(90) NOT NULL,
    applicant uuid NOT NULL REFERENCES users,
    state text NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','APPROVED','SUSPENDED','REJECTED')),
    sharing boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX org_name ON organizations(lower(name)) WHERE state<>'REJECTED';
CREATE TABLE organization_members (
    org uuid REFERENCES organizations,
    member uuid REFERENCES users,
    role text NOT NULL CHECK(role IN ('ADMIN','STAFF')),
    accepted boolean NOT NULL DEFAULT false,
    PRIMARY KEY(org,member)
);
CREATE TABLE collection_desks (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    org uuid NOT NULL REFERENCES organizations,
    name varchar(90) NOT NULL,
    UNIQUE(org,name), UNIQUE(org,id)
);
ALTER TABLE item_reports ADD COLUMN org uuid REFERENCES organizations,
    ADD COLUMN desk uuid, ADD COLUMN intake text,
    ADD FOREIGN KEY(org,desk) REFERENCES collection_desks(org,id),
    ADD CHECK ((org IS NULL AND desk IS NULL AND intake IS NULL)
        OR (org IS NOT NULL AND desk IS NOT NULL AND intake IS NOT NULL AND
           ((kind='LOST' AND intake='LINKED') OR
            (kind='FOUND' AND (intake='RELEASED' OR (intake IN ('REQUESTED','RECEIVED') AND status='ACTIVE'))))));
CREATE INDEX org_reports ON item_reports(org,created_at DESC) WHERE org IS NOT NULL;
ALTER TABLE custody_events DROP CONSTRAINT custody_events_event_check,
    ADD CHECK(event IN ('FOUND','REPORTED','RESERVED','RELEASED','RETURNED','DESK_RECEIVED','DESK_RELEASED')),
    ADD COLUMN desk uuid REFERENCES collection_desks;
ALTER TABLE conversation_reports ADD COLUMN reviewed boolean NOT NULL DEFAULT false;
ALTER TABLE claims ADD COLUMN suggested boolean NOT NULL DEFAULT false;
CREATE TABLE audit_events (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor uuid NOT NULL REFERENCES users,
    event text NOT NULL,
    target uuid NOT NULL,
    org uuid REFERENCES organizations,
    detail varchar(160),
    happened_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
GRANT SELECT,INSERT,UPDATE ON organizations,organization_members TO lostlink_app;
GRANT DELETE ON organization_members TO lostlink_app;
GRANT SELECT,INSERT ON collection_desks,audit_events TO lostlink_app;
GRANT INSERT ON categories TO lostlink_app;
GRANT UPDATE(reviewed) ON conversation_reports TO lostlink_app;

-- Personal reports remain public. Between distinct institutions require mutual consent.
CREATE FUNCTION matching_allowed(a uuid,b uuid) RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (SELECT FROM organizations o WHERE o.id IN (a,b)
        AND (o.state<>'APPROVED' OR (a IS NOT NULL AND b IS NOT NULL AND a<>b AND NOT o.sharing)))
$$;
