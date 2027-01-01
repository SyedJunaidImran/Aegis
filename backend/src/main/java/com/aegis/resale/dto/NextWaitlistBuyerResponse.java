package com.aegis.resale.dto;

import lombok.*;

/**
 * Public response DTO for the next eligible FIFO waitlist buyer.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NextWaitlistBuyerResponse {
    private Long waitlistEntryId;
    private Long userId;
    private String walletAddress;
    private Integer position;
}

