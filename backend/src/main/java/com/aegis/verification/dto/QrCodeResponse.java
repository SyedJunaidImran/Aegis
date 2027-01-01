package com.aegis.verification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO returned to ticket owner containing dynamic QR code parameters.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QrCodeResponse {
    private Long ticketId;
    private Long tokenId;
    private Long eventId;
    private String eventTitle;
    private String nonce;
    private Long issuedAt;
    private Long expiresAt;
    private Long validitySeconds;
    private String signature;
    private String qrPayload;
}

