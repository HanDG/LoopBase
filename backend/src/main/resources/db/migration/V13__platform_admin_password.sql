-- Dedicated PC password credential; platform_admin_grant remains the authorization source.
CREATE TABLE platform_admin_password (
    username varchar(64) PRIMARY KEY CHECK (username = 'admin'),
    identity_id bigint NOT NULL UNIQUE REFERENCES identity(id),
    password_hash varchar(256) NOT NULL,
    must_change boolean NOT NULL DEFAULT true,
    failed_attempts integer NOT NULL DEFAULT 0 CHECK (failed_attempts BETWEEN 0 AND 5),
    locked_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
