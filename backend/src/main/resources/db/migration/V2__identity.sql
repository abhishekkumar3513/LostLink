CREATE TABLE users (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email))),
    display_name varchar(60) NOT NULL CHECK (length(btrim(display_name)) >= 2),
    password_hash varchar(100) NOT NULL,
    verified boolean NOT NULL DEFAULT false,
    suspended boolean NOT NULL DEFAULT false,
    email_alerts boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);

CREATE TABLE roles (name varchar(32) PRIMARY KEY);
INSERT INTO roles VALUES ('USER'), ('ORGANIZATION_ADMIN'), ('PLATFORM_ADMIN');

CREATE TABLE user_roles (
    user_id uuid REFERENCES users ON DELETE CASCADE,
    role varchar(32) REFERENCES roles(name),
    PRIMARY KEY (user_id, role)
);

CREATE TABLE session_tokens (
    digest varchar(64) PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users ON DELETE CASCADE,
    purpose varchar(8) NOT NULL CHECK (purpose IN ('VERIFY','RESET','REFRESH')),
    family uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    used_at timestamptz
);
CREATE UNIQUE INDEX one_active_refresh ON session_tokens(family)
    WHERE purpose = 'REFRESH' AND used_at IS NULL;
CREATE INDEX tokens_by_user ON session_tokens(user_id, purpose) WHERE used_at IS NULL;
CREATE INDEX tokens_by_expiry ON session_tokens(expires_at);

GRANT SELECT, INSERT, UPDATE ON users TO lostlink_app;
GRANT SELECT ON roles TO lostlink_app;
GRANT SELECT, INSERT ON user_roles TO lostlink_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON session_tokens TO lostlink_app;
