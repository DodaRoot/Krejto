package com.krejto.server;

import com.krejto.server.exceptions.ImageUploadRateLimitExceeded;
import com.krejto.server.service.ImageUploadRateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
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
        when(jdbcTemplate.queryForObject(contains("COUNT(*)"), eq(Long.class), eq(userId))).thenReturn(2L);

        rateLimiter.checkAndRecord(userId);

        verify(jdbcTemplate).update(contains("INSERT INTO image_upload_attempts"), eq(userId));
    }

    @Test
    void rejectsUploadActionAtLimit() {
        UUID userId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq(userId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("COUNT(*)"), eq(Long.class), eq(userId))).thenReturn(3L);

        assertThrows(ImageUploadRateLimitExceeded.class, () -> rateLimiter.checkAndRecord(userId));

        verify(jdbcTemplate, never()).update(contains("INSERT INTO image_upload_attempts"), eq(userId));
    }
}
