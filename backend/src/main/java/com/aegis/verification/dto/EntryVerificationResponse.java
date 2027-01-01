package com.aegis.verification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Result returned upon verifying a dynamic QR code for entry.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EntryVerificationResponse {

    private VerificationStatus status;
    private boolean success;
    private String message;
    private Long ticketId;
    private Long tokenId;
    private Long eventId;
    private String eventTitle;
    private String ownerWallet;
    private String transactionHash;
    private Instant verifiedAt;
}

