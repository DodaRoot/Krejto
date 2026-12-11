ALTER TABLE services
    ADD CONSTRAINT chk_services_max_three_urls
        CHECK (cardinality(urls) <= 3);
