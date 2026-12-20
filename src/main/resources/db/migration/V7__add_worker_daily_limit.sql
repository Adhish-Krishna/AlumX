-- Track per-worker daily profile leases aligned to IST (Asia/Kolkata) midnight reset
-- without changing alumni, company, position, or notes table schemas.

CREATE TABLE worker_daily_usage (
    worker_id UUID NOT NULL REFERENCES workers(id) ON DELETE CASCADE,
    usage_date DATE NOT NULL,
    leased_count INTEGER NOT NULL DEFAULT 0 CHECK (leased_count >= 0),
    PRIMARY KEY (worker_id, usage_date)
);

CREATE INDEX idx_worker_daily_usage_date ON worker_daily_usage (usage_date);

INSERT INTO settings (name, value)
VALUES ('worker_daily_limit', '30')
ON CONFLICT (name) DO NOTHING;

ALTER TABLE worker_daily_usage ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        EXECUTE 'REVOKE ALL ON TABLE worker_daily_usage FROM anon';
        EXECUTE 'CREATE POLICY deny_all_anon ON worker_daily_usage FOR ALL TO anon USING (false) WITH CHECK (false)';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        EXECUTE 'REVOKE ALL ON TABLE worker_daily_usage FROM authenticated';
        EXECUTE 'CREATE POLICY deny_all_authenticated ON worker_daily_usage FOR ALL TO authenticated USING (false) WITH CHECK (false)';
    END IF;
END $$;
