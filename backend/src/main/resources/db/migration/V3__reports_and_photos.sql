CREATE TABLE categories (
    name varchar(40) PRIMARY KEY
);
INSERT INTO categories VALUES
    ('Mobile phones'), ('Laptops'), ('Electronics'), ('Wallets'), ('Bags'), ('Keys'),
    ('Documents'), ('ID cards'), ('Jewellery'), ('Watches'), ('Earphones'), ('Clothing'),
    ('Books'), ('Accessories'), ('Personal belongings'), ('Other');

CREATE TABLE item_reports (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES users,
    kind varchar(5) NOT NULL CHECK (kind IN ('LOST','FOUND')),
    status varchar(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CLOSED','WITHDRAWN')),
    title varchar(100) NOT NULL CHECK (length(btrim(title)) >= 3),
    category varchar(40) NOT NULL REFERENCES categories,
    subcategory varchar(60) NOT NULL,
    description varchar(1500) NOT NULL CHECK (length(btrim(description)) >= 5),
    brand varchar(60) NOT NULL,
    model varchar(60) NOT NULL,
    colour varchar(40) NOT NULL,
    attributes varchar(400) NOT NULL,
    area varchar(100) NOT NULL,
    location geography(Point,4326) NOT NULL,
    occurred_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX items_nearby ON item_reports USING gist(location);
CREATE INDEX items_recent ON item_reports(created_at DESC, id) WHERE status='ACTIVE';
CREATE INDEX items_filter ON item_reports(kind,category,occurred_at) WHERE status='ACTIVE';
CREATE INDEX items_by_owner ON item_reports(owner_id,created_at DESC,id);

CREATE TABLE item_private_details (
    report_id uuid PRIMARY KEY REFERENCES item_reports ON DELETE CASCADE,
    identifying_details varchar(1000) NOT NULL
);

-- The object row is committed before writing bytes. A failed upload or edit leaves
-- an unreferenced row which can be retried by the cleanup job.
CREATE TABLE media_objects (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX media_by_age ON media_objects(created_at);
CREATE TABLE item_images (
    report_id uuid REFERENCES item_reports ON DELETE CASCADE,
    position smallint CHECK (position BETWEEN 0 AND 4),
    photo_id uuid NOT NULL UNIQUE REFERENCES media_objects,
    PRIMARY KEY (report_id, position)
);
CREATE TABLE profile_photos (
    user_id uuid PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    photo_id uuid NOT NULL UNIQUE REFERENCES media_objects
);
GRANT SELECT ON categories TO lostlink_app;
GRANT SELECT,INSERT,UPDATE ON item_reports,item_private_details TO lostlink_app;
GRANT SELECT,INSERT,UPDATE,DELETE ON item_images,media_objects,profile_photos TO lostlink_app;
