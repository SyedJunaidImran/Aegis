package com.aegis.resale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;

/**
 * Request payload to purchase a ticket listed on official resale.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PurchaseResaleRequest {

    @NotBlank(message = "Transaction hash is required")
    @Pattern(regexp = "^0x[a-fA-F0-9]{64}$", message = "Invalid transaction hash format")
    private String transactionHash;
}

