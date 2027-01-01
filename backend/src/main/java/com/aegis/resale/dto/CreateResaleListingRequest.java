package com.aegis.resale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.*;

import java.math.BigInteger;

/**
 * Request payload for creating an official resale listing on Aegis secondary market.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateResaleListingRequest {

    @NotNull(message = "Resale price is required")
    @Positive(message = "Resale price must be greater than zero")
    private BigInteger resalePrice;

    @NotBlank(message = "Transaction hash is required")
    @Pattern(regexp = "^0x[a-fA-F0-9]{64}$", message = "Invalid transaction hash format")
    private String transactionHash;

    private Long reservationDurationSeconds;

    private String reservedBuyerWallet;
}

