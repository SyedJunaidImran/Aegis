package com.aegis.verification.service;

import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.EventStatus;
import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.verification.dto.QrCodeResponse;
import com.aegis.verification.dto.QrPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Service responsible for generating cryptographic dynamic QR codes for ticket admission
 * and validating HMAC-SHA256 signatures with constant-time equality checks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QrService {

    private static final int MIN_SECRET_BYTES = 32;

    private final TicketRepository ticketRepository;
    private final BlockchainService blockchainService;
    private final ObjectMapper objectMapper;

    @Value("${aegis.qr.secret}")
    private String qrSecret;

    @Value("${aegis.qr.validity-seconds:30}")
    private long validitySeconds = 30;

    private final SecureRandom secureRandom = new SecureRandom();

    @PostConstruct
    public void validateConfiguration() {
        requireValidQrSecret();
    }

    private byte[] requireValidQrSecret() {
        if (qrSecret == null || qrSecret.isBlank()) {
            throw new IllegalStateException(
                    "QR signing secret is missing. Configure QR_SECRET_KEY (aegis.qr.secret) with at least "
                            + MIN_SECRET_BYTES + " bytes."
            );
        }
        byte[] secretBytes = qrSecret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "QR signing secret is too short (" + secretBytes.length + " bytes). "
                            + "Configure QR_SECRET_KEY (aegis.qr.secret) with at least " + MIN_SECRET_BYTES + " bytes."
            );
        }
        return secretBytes;
    }

    /**
     * Generates a dynamic admission QR code for the authenticated ticket owner.
     * Enforces ownership, ticket status, event status, and on-chain ownership checks.
     */
    @Transactional
    public QrCodeResponse generateTicketQr(Long ticketId, Long requestingUserId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found: " + ticketId));

        if (!ticket.getOwner().getId().equals(requestingUserId)) {
            throw new ForbiddenException("Only the ticket owner can generate an entry QR code");
        }

        if (ticket.getEvent().getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Event has been cancelled");
        }

        if (ticket.getStatus() == TicketStatus.USED) {
            throw new BadRequestException("Ticket has already been used for entry");
        }

        if (ticket.getStatus() == TicketStatus.RESALE) {
            throw new BadRequestException("Ticket is listed for resale and cannot be used for entry");
        }

        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            throw new BadRequestException("Ticket is not confirmed (status: " + ticket.getStatus() + ")");
        }

        if (ticket.getTokenId() == null) {
            throw new BadRequestException("Ticket does not have an associated on-chain token ID");
        }

        // On-chain ticket used check
        if (blockchainService.isTicketUsedOnChain(ticket.getTokenId())) {
            ticket.setStatus(TicketStatus.USED);
            ticketRepository.save(ticket);
            throw new BadRequestException("Ticket has already been used on-chain");
        }

        // On-chain ticket ownership check
        String onChainOwner = blockchainService.getOnChainTicketOwner(ticket.getTokenId());
        if (onChainOwner != null && ticket.getOwner().getWalletAddress() != null) {
            if (!onChainOwner.equalsIgnoreCase(ticket.getOwner().getWalletAddress())) {
                throw new BadRequestException("On-chain NFT ownership mismatch: token is owned by "
                        + onChainOwner + " but user wallet is " + ticket.getOwner().getWalletAddress());
            }
        }

        // Generate 32-byte cryptographically secure random nonce
        byte[] nonceBytes = new byte[32];
        secureRandom.nextBytes(nonceBytes);
        String nonce = HexFormat.of().formatHex(nonceBytes);

        long issuedAt = Instant.now().getEpochSecond();
        long expiresAt = issuedAt + validitySeconds;

        String signature = calculateHmacSha256(ticket.getId(), ticket.getEvent().getId(), nonce, issuedAt, expiresAt);

        QrPayload payload = QrPayload.builder()
                .ticketId(ticket.getId())
                .eventId(ticket.getEvent().getId())
                .nonce(nonce)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .signature(signature)
                .build();

        String qrPayloadJson;
        try {
            qrPayloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize QR payload to JSON", e);
            throw new RuntimeException("Failed to construct QR payload", e);
        }

        return QrCodeResponse.builder()
                .ticketId(ticket.getId())
                .tokenId(ticket.getTokenId())
                .eventId(ticket.getEvent().getId())
                .eventTitle(ticket.getEvent().getTitle())
                .nonce(nonce)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .validitySeconds(validitySeconds)
                .signature(signature)
                .qrPayload(qrPayloadJson)
                .build();
    }

    /**
     * Computes HMAC-SHA256 signature over ticket admission attributes.
     */
    public String calculateHmacSha256(Long ticketId, Long eventId, String nonce, Long issuedAt, Long expiresAt) {
        byte[] secretBytes = requireValidQrSecret();
        String data = ticketId + ":" + eventId + ":" + nonce + ":" + issuedAt + ":" + expiresAt;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(secretBytes, "HmacSHA256");
            mac.init(secretKeySpec);
            byte[] hmacBytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hmacBytes);
        } catch (Exception e) {
            log.error("Error computing HMAC-SHA256 signature", e);
            throw new RuntimeException("Failed to compute QR signature", e);
        }
    }

    /**
     * Verifies the cryptographic signature using constant-time comparison to prevent timing attacks.
     */
    public boolean verifySignature(Long ticketId, Long eventId, String nonce, Long issuedAt, Long expiresAt, String signature) {
        if (ticketId == null || eventId == null || nonce == null || issuedAt == null || expiresAt == null || signature == null) {
            return false;
        }

        String expectedSignature = calculateHmacSha256(ticketId, eventId, nonce, issuedAt, expiresAt);
        return MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }
}

