package com.aegis.ticket.repository;

import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for Ticket entity operations.
 */
@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Optional<Ticket> findByTokenId(Long tokenId);

    boolean existsByTokenId(Long tokenId);

    Page<Ticket> findByOwnerId(Long ownerId, Pageable pageable);

    Page<Ticket> findByEventId(Long eventId, Pageable pageable);

    Optional<Ticket> findByTransactionHash(String transactionHash);

    boolean existsByTransactionHash(String transactionHash);

    boolean existsByEventIdAndOwnerIdAndStatus(Long eventId, Long ownerId, TicketStatus status);

    List<Ticket> findByStatusAndReservedUntilBefore(TicketStatus status, Instant cutoff);

    long countByEventIdAndStatus(Long eventId, TicketStatus status);
}
