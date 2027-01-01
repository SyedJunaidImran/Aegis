package com.aegis.verification.service;

import com.aegis.verification.repository.UsedNonceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("NonceCleanupService Unit Tests")
class NonceCleanupServiceTest {

    @Mock
    private UsedNonceRepository usedNonceRepository;

    @InjectMocks
    private NonceCleanupService nonceCleanupService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(nonceCleanupService, "retentionMinutes", 5L);
    }

    @Test
    @DisplayName("Scenario 12: Purge expired nonces older than retention window (5 minutes)")
    void shouldPurgeExpiredNoncesOlderThanCutoff() {
        when(usedNonceRepository.deleteByExpiresAtBefore(any(Instant.class))).thenReturn(42);

        int deleted = nonceCleanupService.purgeExpiredNonces();

        assertThat(deleted).isEqualTo(42);
        verify(usedNonceRepository).deleteByExpiresAtBefore(any(Instant.class));
    }
}

