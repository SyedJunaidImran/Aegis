package com.aegis.auth.repository;

import com.aegis.auth.entity.WalletChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

/**
 * Spring Data JPA repository for WalletChallenge persistence and atomic state transitions.
 */
@Repository
public interface WalletChallengeRepository extends JpaRepository<WalletChallenge, Long> {

    Optional<WalletChallenge> findByNonce(String nonce);

    /**
     * Atomically consumes a challenge if and only if it has not already been consumed
     * and has not expired. Returns 1 if consumed successfully, 0 if already consumed or expired.
     */
    @Modifying
    @Query("UPDATE WalletChallenge wc " +
           "SET wc.consumed = true, wc.consumedAt = :now " +
           "WHERE wc.id = :id AND wc.consumed = false AND wc.expiresAt > :now")
    int consumeChallengeAtomically(@Param("id") Long id, @Param("now") Instant now);
}

