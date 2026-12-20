-- Migrate AlumX to Redis-free distributed browser workers without changing
-- alumni, company, position, or notes table schemas.

CREATE TABLE workers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'PAUSED', 'BLOCKED', 'REVOKED')),
    last_ip VARCHAR(64),
    last_seen_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_workers_status_last_seen ON workers (status, last_seen_at DESC);

CREATE TABLE worker_invites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    label VARCHAR(100) NOT NULL,
    code_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE profile_leases (
    url VARCHAR(255) PRIMARY KEY REFERENCES alumni(url) ON DELETE CASCADE,
    worker_id UUID NOT NULL REFERENCES workers(id) ON DELETE CASCADE,
    leased_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_profile_leases_expires_at ON profile_leases (expires_at);
CREATE INDEX idx_profile_leases_worker_id ON profile_leases (worker_id);

CREATE TABLE admin_sessions (
    id UUID PRIMARY KEY,
    admin_id INTEGER NOT NULL REFERENCES admin(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_admin_sessions_expires_at ON admin_sessions (expires_at);

CREATE TABLE auth_rate_limits (
    key VARCHAR(255) PRIMARY KEY,
    attempts INTEGER NOT NULL,
    window_reset_at TIMESTAMPTZ NOT NULL
);

-- Drop obsolete single-IP scraping, routing, fallback, and outbox tables
DROP TABLE IF EXISTS fallback_chain;
DROP TABLE IF EXISTS routing;
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS linked_in_accounts;
DROP TABLE IF EXISTS outbox;

-- Replace obsolete inter-request interval setting with distributed lease settings
DELETE FROM settings WHERE name = 'inter_request_interval_seconds';

INSERT INTO settings (name, value) VALUES
    ('worker_lease_timeout_seconds', '300'),
    ('worker_same_ip_cooldown_seconds', '10')
ON CONFLICT (name) DO NOTHING;

-- Supabase PostgREST hardening: enable RLS and deny all access to anon/authenticated roles
ALTER TABLE workers ENABLE ROW LEVEL SECURITY;
ALTER TABLE worker_invites ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_leases ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_rate_limits ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'workers', 'worker_invites', 'profile_leases', 'admin_sessions', 'auth_rate_limits'
    ]
    LOOP
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
            EXECUTE format('REVOKE ALL ON TABLE %I FROM anon', tbl);
            EXECUTE format('CREATE POLICY deny_all_anon ON %I FOR ALL TO anon USING (false) WITH CHECK (false)', tbl);
        END IF;
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
            EXECUTE format('REVOKE ALL ON TABLE %I FROM authenticated', tbl);
            EXECUTE format('CREATE POLICY deny_all_authenticated ON %I FOR ALL TO authenticated USING (false) WITH CHECK (false)', tbl);
        END IF;
    END LOOP;
END $$;
