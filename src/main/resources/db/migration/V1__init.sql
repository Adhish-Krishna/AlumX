-- Consolidated initial schema for LinkedInProfileExtractor (AlumX)
-- PostgreSQL / Supabase

CREATE TABLE admin (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    user_name VARCHAR(64) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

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

CREATE TABLE workers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'PAUSED', 'BLOCKED', 'DISCONNECTED', 'REVOKED')),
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

CREATE TABLE worker_daily_usage (
    worker_id UUID NOT NULL REFERENCES workers(id) ON DELETE CASCADE,
    usage_date DATE NOT NULL,
    leased_count INTEGER NOT NULL DEFAULT 0 CHECK (leased_count >= 0),
    PRIMARY KEY (worker_id, usage_date)
);

CREATE INDEX idx_worker_daily_usage_date ON worker_daily_usage (usage_date);

CREATE TABLE alumni (
    url VARCHAR(255) PRIMARY KEY,
    name VARCHAR(255),
    profile_pic TEXT,
    education TEXT,
    year INTEGER,
    filter_matched BOOLEAN,
    filter_manual_override BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(16) NOT NULL
        CHECK (status IN ('PENDING', 'PROCESSING', 'FINISHED', 'FAILED', 'SCHEDULED')),
    scheduled TIMESTAMPTZ,
    error VARCHAR(512),
    retry_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_alumni_status_scheduled ON alumni (status, scheduled);
CREATE INDEX idx_alumni_created_at ON alumni (created_at DESC);

CREATE TABLE profile_leases (
    url VARCHAR(255) PRIMARY KEY REFERENCES alumni(url) ON DELETE CASCADE,
    worker_id UUID NOT NULL REFERENCES workers(id) ON DELETE CASCADE,
    leased_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_profile_leases_expires_at ON profile_leases (expires_at);
CREATE INDEX idx_profile_leases_worker_id ON profile_leases (worker_id);

CREATE TABLE notes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    url VARCHAR(255) NOT NULL REFERENCES alumni(url) ON DELETE CASCADE,
    note TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notes_url ON notes (url);

CREATE TABLE company (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(255) NOT NULL,
    logo TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE position (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    url VARCHAR(255) NOT NULL REFERENCES alumni(url) ON DELETE CASCADE,
    company_id UUID NOT NULL REFERENCES company(id) ON DELETE CASCADE,
    position VARCHAR(255) NOT NULL,
    is_latest BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_position_url ON position (url);

CREATE TABLE settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    value TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Default settings
INSERT INTO settings (name, value) VALUES
    ('max_profile_retries', '1'),
    ('worker_lease_timeout_seconds', '300'),
    ('worker_same_ip_cooldown_seconds', '10'),
    ('worker_daily_limit', '30')
ON CONFLICT (name) DO NOTHING;

-- Supabase PostgREST hardening: enable RLS and deny all access to anon/authenticated roles
ALTER TABLE admin ENABLE ROW LEVEL SECURITY;
ALTER TABLE admin_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE workers ENABLE ROW LEVEL SECURITY;
ALTER TABLE worker_invites ENABLE ROW LEVEL SECURITY;
ALTER TABLE worker_daily_usage ENABLE ROW LEVEL SECURITY;
ALTER TABLE alumni ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_leases ENABLE ROW LEVEL SECURITY;
ALTER TABLE notes ENABLE ROW LEVEL SECURITY;
ALTER TABLE company ENABLE ROW LEVEL SECURITY;
ALTER TABLE position ENABLE ROW LEVEL SECURITY;
ALTER TABLE settings ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'admin', 'admin_sessions', 'auth_rate_limits',
        'workers', 'worker_invites', 'worker_daily_usage',
        'alumni', 'profile_leases', 'notes', 'company', 'position', 'settings'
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
