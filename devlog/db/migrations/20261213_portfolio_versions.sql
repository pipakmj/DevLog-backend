-- Run once after restoring and checking an encrypted backup.
-- Empty until the first change. Deleting the portfolio also removes its private history.
ALTER TABLE portfolios ADD COLUMN version_history JSON NULL;
