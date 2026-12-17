ALTER TABLE alumni
    ADD COLUMN IF NOT EXISTS retry_count INTEGER NOT NULL DEFAULT 0;

INSERT INTO settings (name, value)
VALUES ('max_profile_retries', '1')
ON CONFLICT (name) DO NOTHING;
