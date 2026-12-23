-- Search and pagination indexes for LinkedInProfileExtractor (AlumX)
-- Supports year-grouped public listing, paginated admin listing, and fast ILIKE substring search.

-- Ensure pg_trgm is available without requiring database-level CREATE privilege when pre-installed
-- (e.g., Supabase where pg_trgm is enabled in the extensions schema via the dashboard).
DO $$
DECLARE
    trgm_schema TEXT;
    idx_opclass TEXT;
BEGIN
    SELECT n.nspname INTO trgm_schema
    FROM pg_extension e
    JOIN pg_namespace n ON n.oid = e.extnamespace
    WHERE e.extname = 'pg_trgm';

    IF trgm_schema IS NULL THEN
        BEGIN
            CREATE EXTENSION pg_trgm;
            SELECT n.nspname INTO trgm_schema
            FROM pg_extension e
            JOIN pg_namespace n ON n.oid = e.extnamespace
            WHERE e.extname = 'pg_trgm';
        EXCEPTION WHEN insufficient_privilege THEN
            RAISE EXCEPTION 'Extension pg_trgm is not installed and current role lacks CREATE privilege on database. Enable pg_trgm in Supabase Dashboard (Database -> Extensions) or run CREATE EXTENSION pg_trgm as an admin role.';
        END;
    END IF;

    idx_opclass := quote_ident(trgm_schema) || '.gin_trgm_ops';

    EXECUTE format('CREATE INDEX IF NOT EXISTS idx_alumni_name_trgm ON alumni USING gin (name %s)', idx_opclass);
    EXECUTE format('CREATE INDEX IF NOT EXISTS idx_alumni_education_trgm ON alumni USING gin (education %s)', idx_opclass);
    EXECUTE format('CREATE INDEX IF NOT EXISTS idx_alumni_url_trgm ON alumni USING gin (url %s)', idx_opclass);
    EXECUTE format('CREATE INDEX IF NOT EXISTS idx_company_name_trgm ON company USING gin (name %s)', idx_opclass);
    EXECUTE format('CREATE INDEX IF NOT EXISTS idx_position_title_trgm ON position USING gin (position %s)', idx_opclass);
END $$;

-- B-tree indexes for deterministic paginated sorting and filtering
CREATE INDEX IF NOT EXISTS idx_alumni_public_year_sort
    ON alumni (status, year DESC NULLS LAST, created_at DESC, url ASC);

CREATE INDEX IF NOT EXISTS idx_alumni_status_matched_year_sort
    ON alumni (status, filter_matched, year DESC NULLS LAST, created_at DESC, url ASC);

CREATE INDEX IF NOT EXISTS idx_alumni_created_at_url
    ON alumni (created_at DESC, url ASC);

CREATE INDEX IF NOT EXISTS idx_alumni_status_created_at_url
    ON alumni (status, created_at DESC, url ASC);

-- Foreign-key and lookup indexes for EXISTS position/company subqueries
CREATE INDEX IF NOT EXISTS idx_position_company_id
    ON position (company_id);

CREATE INDEX IF NOT EXISTS idx_position_url_latest
    ON position (url, is_latest);
