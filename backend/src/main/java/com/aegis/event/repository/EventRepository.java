package com.aegis.event.repository;

import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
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
import java.util.Optional;

/**
 * Spring Data JPA repository for Event entity operations.
 */
@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdWithLock(@Param("id") Long id);

    Page<Event> findByStatus(EventStatus status, Pageable pageable);

    Page<Event> findByStatusIn(Collection<EventStatus> statuses, Pageable pageable);

    Page<Event> findByOrganizerId(Long organizerId, Pageable pageable);

    Optional<Event> findByBlockchainEventId(String blockchainEventId);

    Page<Event> findByStatusAndEventDateAfter(EventStatus status, Instant date, Pageable pageable);

    boolean existsByTitle(String title);

    Optional<Event> findByTitle(String title);
}
