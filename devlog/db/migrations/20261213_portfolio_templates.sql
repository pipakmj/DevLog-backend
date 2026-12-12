-- Apply once after a verified backup. A null value renders as BASIC.
ALTER TABLE portfolios ADD COLUMN template_id VARCHAR(16) NULL;
