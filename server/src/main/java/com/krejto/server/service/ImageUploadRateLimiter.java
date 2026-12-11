package com.krejto.server.service;

import com.krejto.server.exceptions.ImageUploadRateLimitExceeded;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class ImageUploadRateLimiter {
    private static final int MAX_UPLOAD_ACTIONS_PER_WINDOW = 3;

    private final JdbcTemplate jdbcTemplate;

    public ImageUploadRateLimiter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean checkAndRecord(UUID userId) {
        jdbcTemplate.queryForObject(
                "SELECT 1 FROM users WHERE id = ? FOR UPDATE",
                Integer.class,
                userId);

        Boolean coolingDown = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM image_upload_cooldowns WHERE user_id = ? AND cooldown_until > CURRENT_TIMESTAMP)",
                Boolean.class,
                userId);
        if (Boolean.TRUE.equals(coolingDown)) return false;

        jdbcTemplate.update(
                "DELETE FROM image_upload_cooldowns WHERE user_id = ? AND cooldown_until <= CURRENT_TIMESTAMP",
                userId);
        jdbcTemplate.update(
                "DELETE FROM image_upload_attempts WHERE user_id = ? AND attempted_at < CURRENT_TIMESTAMP - INTERVAL '5 minutes'",
                userId);

        Long uploadActions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM image_upload_attempts WHERE user_id = ? AND attempted_at >= CURRENT_TIMESTAMP - INTERVAL '5 minutes'",
                Long.class,
                userId);

        if (uploadActions != null && uploadActions >= MAX_UPLOAD_ACTIONS_PER_WINDOW) {
            jdbcTemplate.update(
                    "INSERT INTO image_upload_cooldowns (user_id, cooldown_until) VALUES (?, CURRENT_TIMESTAMP + INTERVAL '5 minutes') " +
                            "ON CONFLICT (user_id) DO UPDATE SET cooldown_until = EXCLUDED.cooldown_until",
                    userId);
            return false;
        }

        jdbcTemplate.update(
                "INSERT INTO image_upload_attempts (user_id) VALUES (?)",
                userId);
        return true;
    }
}
