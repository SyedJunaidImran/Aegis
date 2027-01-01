package com.aegis.verification.repository;

import com.aegis.verification.entity.UsedNonce;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/**
 * Spring Data JPA repository for UsedNonce replay-protection operations.
 */
@Repository
public interface UsedNonceRepository extends JpaRepository<UsedNonce, String> {

    boolean existsByNonce(String nonce);

    @Modifying
    @Query("DELETE FROM UsedNonce u WHERE u.expiresAt < :cutoff")
    int deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}

