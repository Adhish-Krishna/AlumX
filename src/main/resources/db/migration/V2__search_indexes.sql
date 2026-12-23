-- Search and pagination indexes for LinkedInProfileExtractor (AlumX)
-- Supports year-grouped public listing, paginated admin listing, and fast ILIKE substring search.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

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

-- GIN trigram indexes for fast case-insensitive substring (ILIKE '%term%') search
CREATE INDEX IF NOT EXISTS idx_alumni_name_trgm
    ON alumni USING gin (name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_alumni_education_trgm
    ON alumni USING gin (education gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_alumni_url_trgm
    ON alumni USING gin (url gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_company_name_trgm
    ON company USING gin (name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_position_title_trgm
    ON position USING gin (position gin_trgm_ops);
