-- Run once on the existing schema after verifying a restorable backup.
-- Requires nullable posts.project_id and the original ON DELETE CASCADE constraint.
ALTER TABLE posts
    DROP FOREIGN KEY FKnm3g6vrsvvjgy6dyxi81m4bfg,
    ADD CONSTRAINT fk_posts_project_preserve
        FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE SET NULL;
