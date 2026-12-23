-- Align public alumni year sorting indexes to ASC NULLS LAST

DROP INDEX IF EXISTS idx_alumni_public_year_sort;
DROP INDEX IF EXISTS idx_alumni_status_matched_year_sort;

CREATE INDEX IF NOT EXISTS idx_alumni_public_year_sort
    ON alumni (status, year ASC NULLS LAST, created_at DESC, url ASC);

CREATE INDEX IF NOT EXISTS idx_alumni_status_matched_year_sort
    ON alumni (status, filter_matched, year ASC NULLS LAST, created_at DESC, url ASC);
