package com.aegis.resale.repository;

import com.aegis.resale.entity.ResaleListing;
import com.aegis.resale.entity.ResaleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for ResaleListing entity operations.
 */
@Repository
public interface ResaleListingRepository extends JpaRepository<ResaleListing, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ResaleListing r WHERE r.id = :id")
    Optional<ResaleListing> findByIdWithLock(@Param("id") Long id);

    Page<ResaleListing> findByStatus(ResaleStatus status, Pageable pageable);

    Page<ResaleListing> findByStatusIn(Collection<ResaleStatus> statuses, Pageable pageable);

    Page<ResaleListing> findByTicketEventIdAndStatusIn(Long eventId, Collection<ResaleStatus> statuses, Pageable pageable);

    boolean existsByTicketIdAndStatusIn(Long ticketId, Collection<ResaleStatus> statuses);

    Optional<ResaleListing> findByTicketId(Long ticketId);

    Page<ResaleListing> findBySellerId(Long sellerId, Pageable pageable);

    List<ResaleListing> findByReservedBuyerIdAndStatus(Long reservedBuyerId, ResaleStatus status);

    List<ResaleListing> findByStatusAndReservedUntilBefore(ResaleStatus status, Instant cutoff);
}

