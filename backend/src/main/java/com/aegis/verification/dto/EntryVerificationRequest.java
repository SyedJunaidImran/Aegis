package com.aegis.verification.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO submitted by gate staff scanner to verify admission.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EntryVerificationRequest {

    /**
     * Raw scanned QR code string (JSON containing ticketId, eventId, nonce, timestamps, signature).
     */
    @NotBlank(message = "QR payload must not be blank")
    private String qrPayload;

    /**
     * Optional event ID representing the event gate where the scanner is currently operating.
     */
    private Long scannerEventId;
}

