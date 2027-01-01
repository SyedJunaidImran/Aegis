package com.aegis.resale.repository;

import com.aegis.resale.entity.WaitlistEntry;
import com.aegis.resale.entity.WaitlistStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for FIFO WaitlistEntry operations.
 */
@Repository
public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, Long> {

    Optional<WaitlistEntry> findByEventIdAndUserId(Long eventId, Long userId);

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    /**
     * Retrieves the next eligible buyer in FIFO order (lowest position, earliest join time).
     */
    Optional<WaitlistEntry> findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(
            Long eventId,
            WaitlistStatus status
    );

    Page<WaitlistEntry> findByEventIdAndStatusOrderByPositionAsc(
            Long eventId,
            WaitlistStatus status,
            Pageable pageable
    );

    long countByEventIdAndStatus(Long eventId, WaitlistStatus status);

    long countByEventIdAndStatusAndPositionLessThan(Long eventId, WaitlistStatus status, Integer position);

    Optional<WaitlistEntry> findFirstByUserIdAndStatus(Long userId, WaitlistStatus status);

    Optional<WaitlistEntry> findFirstByEventIdAndUserIdAndStatusIn(
            Long eventId,
            Long userId,
            java.util.Collection<WaitlistStatus> statuses
    );

    @Query("SELECT COALESCE(MAX(w.position), 0) FROM WaitlistEntry w WHERE w.event.id = :eventId")
    Integer findMaxPositionByEventId(@Param("eventId") Long eventId);
}

