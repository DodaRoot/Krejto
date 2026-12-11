package com.krejto.server;

import com.krejto.server.service.ImageUploadRateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ImageUploadRateLimiterTests {
    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private ImageUploadRateLimiter rateLimiter;

    @Test
    void recordsUploadActionWhenAccountIsBelowLimit() {
        UUID userId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq(userId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(userId))).thenReturn(false);
        when(jdbcTemplate.queryForObject(contains("COUNT(*)"), eq(Long.class), eq(userId))).thenReturn(2L);

        assertTrue(rateLimiter.checkAndRecord(userId));

        verify(jdbcTemplate).update(contains("INSERT INTO image_upload_attempts"), eq(userId));
    }

    @Test
    void startsCooldownWhenAccountExceedsLimit() {
        UUID userId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq(userId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(userId))).thenReturn(false);
        when(jdbcTemplate.queryForObject(contains("COUNT(*)"), eq(Long.class), eq(userId))).thenReturn(3L);

        assertFalse(rateLimiter.checkAndRecord(userId));

        verify(jdbcTemplate).update(contains("INSERT INTO image_upload_cooldowns"), eq(userId));
        verify(jdbcTemplate, never()).update(contains("INSERT INTO image_upload_attempts"), eq(userId));
    }

    @Test
    void rejectsActionsDuringCooldownWithoutExtendingIt() {
        UUID userId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq(userId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq(userId))).thenReturn(true);

        assertFalse(rateLimiter.checkAndRecord(userId));

        verify(jdbcTemplate, never()).update(contains("INSERT INTO image_upload_cooldowns"), eq(userId));
        verify(jdbcTemplate, never()).update(contains("INSERT INTO image_upload_attempts"), eq(userId));
        verify(jdbcTemplate, never()).queryForObject(contains("COUNT(*)"), eq(Long.class), eq(userId));
    }
}
