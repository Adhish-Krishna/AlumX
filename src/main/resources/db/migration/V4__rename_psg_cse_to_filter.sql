-- Rename alumni.psg_cse to nullable alumni.filter_matched.
-- Initially no global filter is configured; admins configure profile_filter in Settings.

ALTER TABLE alumni
    RENAME COLUMN psg_cse TO filter_matched;
