-- Allow workers to record a clean self-disconnect while persisting historical usage data.
ALTER TABLE workers DROP CONSTRAINT IF EXISTS workers_status_check;

ALTER TABLE workers
    ADD CONSTRAINT workers_status_check
    CHECK (status IN ('ACTIVE', 'PAUSED', 'BLOCKED', 'DISCONNECTED', 'REVOKED'));
