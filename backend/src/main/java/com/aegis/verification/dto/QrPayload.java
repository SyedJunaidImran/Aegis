package com.aegis.verification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Data structure encoded directly into dynamic admission QR codes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QrPayload {
    private Long ticketId;
    private Long eventId;
    private String nonce;
    private Long issuedAt;
    private Long expiresAt;
    private String signature;
}

