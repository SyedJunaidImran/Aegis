package com.aegis.verification.service;

import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import com.aegis.verification.dto.EntryVerificationRequest;
import com.aegis.verification.dto.EntryVerificationResponse;
import com.aegis.verification.dto.QrPayload;
import com.aegis.verification.dto.VerificationStatus;
import com.aegis.verification.entity.UsedNonce;
import com.aegis.verification.repository.UsedNonceRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Service responsible for validating admission at event gates.
 * Enforces cryptographic signature verification, timestamp expiration, replay protection,
 * event match, and on-chain check-in via the authorized backend relayer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EntryVerificationService {

    private final TicketRepository ticketRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final UsedNonceRepository usedNonceRepository;
    private final BlockchainService blockchainService;
    private final QrService qrService;
    private final ObjectMapper objectMapper;

    /**
     * Verifies admission ticket QR code and records on-chain entry.
     */
    @Transactional
    public EntryVerificationResponse verifyEntry(EntryVerificationRequest request, Long scannerUserId) {
        // 1. Authorize scanner user
        User scanner = userRepository.findById(scannerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Scanner user not found: " + scannerUserId));

        if (scanner.getRole() != Role.ROLE_ORGANIZER && scanner.getRole() != Role.ROLE_ADMIN) {
            throw new ForbiddenException("User does not have scanner privileges");
        }

        // 2. Parse QR payload
        QrPayload payload;
        try {
            payload = objectMapper.readValue(request.getQrPayload(), QrPayload.class);
        } catch (JsonProcessingException e) {
            log.warn("Invalid QR payload JSON received: {}", request.getQrPayload());
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_SIGNATURE)
                    .success(false)
                    .message("Invalid QR code payload format")
                    .verifiedAt(Instant.now())
                    .build();
        }

        if (payload == null || payload.getTicketId() == null || payload.getEventId() == null
                || payload.getNonce() == null || payload.getIssuedAt() == null
                || payload.getExpiresAt() == null || payload.getSignature() == null) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_SIGNATURE)
                    .success(false)
                    .message("QR code payload is missing required attributes")
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 3. Verify cryptographic HMAC-SHA256 signature (constant-time)
        boolean signatureValid = qrService.verifySignature(
                payload.getTicketId(),
                payload.getEventId(),
                payload.getNonce(),
                payload.getIssuedAt(),
                payload.getExpiresAt(),
                payload.getSignature()
        );

        if (!signatureValid) {
            log.warn("QR code signature verification failed for ticket #{}", payload.getTicketId());
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_SIGNATURE)
                    .success(false)
                    .message("Invalid cryptographic signature on admission QR")
                    .ticketId(payload.getTicketId())
                    .eventId(payload.getEventId())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 4. Verify expiration timestamp (30-second TTL)
        long currentEpoch = Instant.now().getEpochSecond();
        if (payload.getExpiresAt() < currentEpoch) {
            log.info("QR code expired for ticket #{} (expired at {}, current {})",
                    payload.getTicketId(), payload.getExpiresAt(), currentEpoch);
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.EXPIRED)
                    .success(false)
                    .message("QR code has expired. Please refresh the QR code.")
                    .ticketId(payload.getTicketId())
                    .eventId(payload.getEventId())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 5. Verify scanner event gate match (if scannerEventId is specified)
        if (request.getScannerEventId() != null && !request.getScannerEventId().equals(payload.getEventId())) {
            log.warn("Event gate mismatch: scanner event ID {}, payload event ID {}",
                    request.getScannerEventId(), payload.getEventId());
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.WRONG_EVENT)
                    .success(false)
                    .message(String.format("Ticket is for event #%d, but gate scanner is operating for event #%d",
                            payload.getEventId(), request.getScannerEventId()))
                    .ticketId(payload.getTicketId())
                    .eventId(payload.getEventId())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 6. Verify organizer authorization for this specific event
        if (scanner.getRole() == Role.ROLE_ORGANIZER) {
            Event event = eventRepository.findById(payload.getEventId()).orElse(null);
            if (event != null && !event.getOrganizer().getId().equals(scannerUserId)) {
                throw new ForbiddenException("Organizer is not authorized to scan tickets for this event");
            }
        }

        // 7. Verify ticket existence and event association
        Optional<Ticket> ticketOpt = ticketRepository.findById(payload.getTicketId());
        if (ticketOpt.isEmpty()) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_TICKET)
                    .success(false)
                    .message("Ticket not found in platform database: " + payload.getTicketId())
                    .ticketId(payload.getTicketId())
                    .eventId(payload.getEventId())
                    .verifiedAt(Instant.now())
                    .build();
        }

        Ticket ticket = ticketOpt.get();

        if (!ticket.getEvent().getId().equals(payload.getEventId())) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.WRONG_EVENT)
                    .success(false)
                    .message("Ticket does not belong to the event indicated in the QR payload")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 8. Verify event not cancelled
        if (ticket.getEvent().getStatus() == EventStatus.CANCELLED) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_TICKET)
                    .success(false)
                    .message("Event has been cancelled. Ticket is void.")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 9. Verify ticket state
        if (ticket.getStatus() == TicketStatus.USED) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.ALREADY_USED)
                    .success(false)
                    .message("Ticket has already been used for entry")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        if (ticket.getStatus() == TicketStatus.RESALE) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_TICKET)
                    .success(false)
                    .message("Ticket is currently listed for resale and cannot be used for admission")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_TICKET)
                    .success(false)
                    .message("Ticket is not in CONFIRMED state (current: " + ticket.getStatus() + ")")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        if (ticket.getTokenId() == null) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.INVALID_TICKET)
                    .success(false)
                    .message("Ticket has no confirmed on-chain token ID")
                    .ticketId(ticket.getId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 10. Verify on-chain used state
        if (blockchainService.isTicketUsedOnChain(ticket.getTokenId())) {
            ticket.setStatus(TicketStatus.USED);
            ticketRepository.save(ticket);
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.ALREADY_USED)
                    .success(false)
                    .message("Ticket is already marked as used on the smart contract")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 11. Verify on-chain NFT ownership
        String onChainOwner = blockchainService.getOnChainTicketOwner(ticket.getTokenId());
        if (onChainOwner != null && ticket.getOwner().getWalletAddress() != null) {
            if (!onChainOwner.equalsIgnoreCase(ticket.getOwner().getWalletAddress())) {
                log.warn("NFT ownership mismatch: on-chain owner {}, ticket owner wallet {}",
                        onChainOwner, ticket.getOwner().getWalletAddress());
                return EntryVerificationResponse.builder()
                        .status(VerificationStatus.OWNERSHIP_MISMATCH)
                        .success(false)
                        .message("On-chain NFT owner (" + onChainOwner + ") does not match registered ticket owner ("
                                + ticket.getOwner().getWalletAddress() + ")")
                        .ticketId(ticket.getId())
                        .tokenId(ticket.getTokenId())
                        .eventId(ticket.getEvent().getId())
                        .eventTitle(ticket.getEvent().getTitle())
                        .ownerWallet(onChainOwner)
                        .verifiedAt(Instant.now())
                        .build();
            }
        }

        // 12. Nonce replay check & atomic consumption
        if (usedNonceRepository.existsByNonce(payload.getNonce())) {
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.ALREADY_USED)
                    .success(false)
                    .message("QR code nonce has already been consumed")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        UsedNonce usedNonce = UsedNonce.builder()
                .nonce(payload.getNonce())
                .ticket(ticket)
                .consumedAt(Instant.now())
                .expiresAt(Instant.ofEpochSecond(payload.getExpiresAt()))
                .build();

        try {
            usedNonceRepository.saveAndFlush(usedNonce);
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent duplicate scan detected for nonce {}", payload.getNonce());
            return EntryVerificationResponse.builder()
                    .status(VerificationStatus.ALREADY_USED)
                    .success(false)
                    .message("QR code nonce has already been consumed (concurrent gate scan detected)")
                    .ticketId(ticket.getId())
                    .tokenId(ticket.getTokenId())
                    .eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .verifiedAt(Instant.now())
                    .build();
        }

        // 13. Record entry on-chain via dedicated backend relayer
        String txHash = blockchainService.recordEntryOnChain(ticket.getTokenId());

        // 14. Update ticket status in database to USED
        ticket.setStatus(TicketStatus.USED);
        ticketRepository.save(ticket);

        log.info("Entry granted for ticket #{} (token #{}, tx {})", ticket.getId(), ticket.getTokenId(), txHash);

        return EntryVerificationResponse.builder()
                .status(VerificationStatus.VALID)
                .success(true)
                .message("Admission granted")
                .ticketId(ticket.getId())
                .tokenId(ticket.getTokenId())
                .eventId(ticket.getEvent().getId())
                .eventTitle(ticket.getEvent().getTitle())
                .ownerWallet(ticket.getOwner().getWalletAddress())
                .transactionHash(txHash)
                .verifiedAt(Instant.now())
                .build();
    }
}

