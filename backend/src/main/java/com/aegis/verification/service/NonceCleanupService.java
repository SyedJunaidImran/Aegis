package com.aegis.verification.service;

import com.aegis.verification.repository.UsedNonceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Scheduled cleanup service to purge expired dynamic QR nonces from the replay protection table.
 * Adheres to the configured retention window (default 5 minutes past expiry).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NonceCleanupService {

    private final UsedNonceRepository usedNonceRepository;

    @Value("${aegis.qr.retention-minutes:5}")
    private long retentionMinutes = 5;

    /**
     * Purges expired used nonces whose expiration timestamp is older than the retention window.
     */
    @Scheduled(fixedRateString = "${aegis.qr.cleanup-interval-ms:60000}")
    @Transactional
    public int purgeExpiredNonces() {
        Instant cutoff = Instant.now().minus(retentionMinutes, ChronoUnit.MINUTES);
        int deletedCount = usedNonceRepository.deleteByExpiresAtBefore(cutoff);
        if (deletedCount > 0) {
            log.info("Purged {} expired used nonces older than cutoff {}", deletedCount, cutoff);
        }
        return deletedCount;
    }
}

