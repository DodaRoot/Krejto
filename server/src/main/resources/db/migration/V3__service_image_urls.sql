ALTER TABLE services
    ADD COLUMN urls text[] NOT NULL DEFAULT '{}';
