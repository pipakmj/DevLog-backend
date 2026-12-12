-- Keep the original URL as the primary repository for existing clients.
-- Additional entries are canonical GitHub HTTPS URLs, one per line.
ALTER TABLE projects ADD COLUMN additional_github_urls TEXT NULL;
