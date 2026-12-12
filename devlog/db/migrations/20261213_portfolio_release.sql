-- Apply once after verifying a restorable backup. No backfill is needed.
ALTER TABLE projects ADD COLUMN portfolio_draft TEXT NULL;
ALTER TABLE portfolios ADD COLUMN portfolio_title VARCHAR(120) NULL;
ALTER TABLE portfolios ADD COLUMN view_counts TEXT NULL;
