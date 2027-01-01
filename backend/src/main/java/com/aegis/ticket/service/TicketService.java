package com.aegis.ticket.service;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.blockchain.dto.PurchaseTicketRequest;
import com.aegis.blockchain.dto.TicketMintRecord;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.ticket.dto.TicketResponse;
import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Service managing ticket purchases, NFT mint verification, and user ticket inventories.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BlockchainService blockchainService;

    /**
     * Completes a ticket purchase by validating the on-chain mint transaction receipt,
     * associating the NFT with the user's wallet, and persisting the confirmed ticket record.
     */
    @Transactional
    public TicketResponse purchaseTicket(UserPrincipal principal, Long eventId, PurchaseTicketRequest request) {
        User buyer = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", principal.getId()));

        if (buyer.getWalletAddress() == null || buyer.getWalletAddress().trim().isEmpty()) {
            throw new BadRequestException("You must link a verified Ethereum wallet to your account before purchasing tickets");
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        if (event.getStatus() != EventStatus.ACTIVE) {
            throw new BadRequestException("Event is not currently active for ticket purchasing (status: " + event.getStatus() + ")");
        }

        if (event.getEventDate() != null && event.getEventDate().isBefore(Instant.now())) {
            throw new BadRequestException("Cannot purchase tickets for an event that has already occurred");
        }

        int sold = event.getTicketsSold() != null ? event.getTicketsSold() : 0;
        int max = event.getMaxTickets() != null ? event.getMaxTickets() : 0;
        if (sold >= max) {
            throw new BadRequestException("Event is completely sold out");
        }

        String txHash = request.getTransactionHash().trim();

        // 1. Replay prevention: check if this transaction hash has already been processed
        if (ticketRepository.existsByTransactionHash(txHash)) {
            throw new BadRequestException("Transaction hash has already been processed: " + txHash);
        }

        // 2. Strict blockchain verification: verify receipt, status, contract, eventId, buyer, and face-value price
        TicketMintRecord mintRecord = blockchainService.verifyTicketMint(
                txHash,
                eventId,
                buyer.getWalletAddress(),
                event.getTicketPrice()
        );

        // 3. Uniqueness enforcement: ensure token ID is not duplicate
        if (ticketRepository.existsByTokenId(mintRecord.getTokenId())) {
            throw new BadRequestException("Token ID #" + mintRecord.getTokenId() + " has already been issued in the database");
        }

        // 4. Atomically persist confirmed ticket
        Ticket ticket = Ticket.builder()
                .event(event)
                .owner(buyer)
                .tokenId(mintRecord.getTokenId())
                .transactionHash(txHash)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(mintRecord.getPricePaid())
                .purchasedAt(Instant.now())
                .build();

        ticket = ticketRepository.save(ticket);

        // 5. Update event tickets sold and capacity status
        event.setTicketsSold(sold + 1);
        if (event.getTicketsSold() >= max) {
            event.setStatus(EventStatus.SOLD_OUT);
            log.info("Event ID {} is now SOLD OUT ({} tickets sold)", event.getId(), event.getTicketsSold());
        }
        eventRepository.save(event);

        log.info("Successfully booked ticket ID #{} (Token #{} on event ID {}) for user ID {} (tx: {})",
                ticket.getId(), ticket.getTokenId(), event.getId(), buyer.getId(), txHash);

        return TicketResponse.fromEntity(ticket);
    }

    /**
     * Lists tickets owned by the authenticated user.
     */
    @Transactional(readOnly = true)
    public Page<TicketResponse> getMyTickets(UserPrincipal principal, Pageable pageable) {
        return ticketRepository.findByOwnerId(principal.getId(), pageable)
                .map(TicketResponse::fromEntity);
    }

    /**
     * Retrieves ticket details by ticket ID with strict authorization checks.
     */
    @Transactional(readOnly = true)
    public TicketResponse getTicketById(UserPrincipal principal, Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket", "id", ticketId));

        boolean isOwner = ticket.getOwner().getId().equals(principal.getId());
        boolean isOrganizer = ticket.getEvent().getOrganizer().getId().equals(principal.getId());
        boolean isAdmin = principal.getRole() == Role.ROLE_ADMIN;

        if (!isOwner && !isOrganizer && !isAdmin) {
            log.warn("Access denied: User ID {} attempted to access ticket ID {} owned by user ID {}",
                    principal.getId(), ticketId, ticket.getOwner().getId());
            throw new ForbiddenException("You do not have permission to access this ticket");
        }

        return TicketResponse.fromEntity(ticket);
    }
}

