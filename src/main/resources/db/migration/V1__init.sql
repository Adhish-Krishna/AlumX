-- Initial schema for LinkedInProfileExtractor (Supabase / PostgreSQL)

CREATE TABLE admin (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    user_name VARCHAR(64) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE linked_in_accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    cookie TEXT NOT NULL,
    user_agent TEXT NOT NULL,
    rate_limit INTEGER NOT NULL CHECK (rate_limit > 0),
    interval VARCHAR(16) NOT NULL CHECK (interval IN ('SECOND', 'MINUTE', 'HOUR', 'DAY', 'MONTH')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE alumni (
    url VARCHAR(255) PRIMARY KEY,
    name VARCHAR(255),
    profile_pic TEXT,
    education TEXT,
    year INTEGER,
    psg_cse BOOLEAN,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'FINISHED', 'FAILED', 'SCHEDULED')),
    scheduled TIMESTAMPTZ,
    error VARCHAR(512),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_alumni_status_scheduled ON alumni (status, scheduled);
CREATE INDEX idx_alumni_created_at ON alumni (created_at DESC);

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

CREATE TABLE routing (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE fallback_chain (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES linked_in_accounts(id) ON DELETE CASCADE,
    routing_id UUID NOT NULL REFERENCES routing(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position >= 0),
    UNIQUE (routing_id, position),
    UNIQUE (routing_id, account_id)
);

CREATE TABLE settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    value TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_status_created ON outbox (status, created_at);

-- Default settings
INSERT INTO settings (name, value)
VALUES ('inter_request_interval_seconds', '30')
ON CONFLICT (name) DO NOTHING;

-- Supabase PostgREST hardening: enable RLS and deny all access to anon/authenticated roles
ALTER TABLE admin ENABLE ROW LEVEL SECURITY;
ALTER TABLE linked_in_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE alumni ENABLE ROW LEVEL SECURITY;
ALTER TABLE notes ENABLE ROW LEVEL SECURITY;
ALTER TABLE company ENABLE ROW LEVEL SECURITY;
ALTER TABLE position ENABLE ROW LEVEL SECURITY;
ALTER TABLE routing ENABLE ROW LEVEL SECURITY;
ALTER TABLE fallback_chain ENABLE ROW LEVEL SECURITY;
ALTER TABLE settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE outbox ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'admin', 'linked_in_accounts', 'alumni', 'notes', 'company',
        'position', 'routing', 'fallback_chain', 'settings', 'outbox'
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
