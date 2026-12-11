package com.krejto.server.service;

import com.krejto.server.exceptions.ImageUploadRateLimitExceeded;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class ImageUploadRateLimiter {
    private static final int MAX_UPLOAD_ACTIONS_PER_HOUR = 3;

    private final JdbcTemplate jdbcTemplate;

    public ImageUploadRateLimiter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkAndRecord(UUID userId) {
        jdbcTemplate.queryForObject(
                "SELECT 1 FROM users WHERE id = ? FOR UPDATE",
                Integer.class,
                userId);

        jdbcTemplate.update(
                "DELETE FROM image_upload_attempts WHERE user_id = ? AND attempted_at < CURRENT_TIMESTAMP - INTERVAL '1 hour'",
                userId);

        Long uploadActions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM image_upload_attempts WHERE user_id = ? AND attempted_at >= CURRENT_TIMESTAMP - INTERVAL '1 hour'",
                Long.class,
                userId);

        if (uploadActions != null && uploadActions >= MAX_UPLOAD_ACTIONS_PER_HOUR) {
            throw new ImageUploadRateLimitExceeded();
        }

        jdbcTemplate.update(
                "INSERT INTO image_upload_attempts (user_id) VALUES (?)",
                userId);
    }
}
