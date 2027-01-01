package com.aegis.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload containing the EIP-191 personal_sign signature for wallet verification.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletVerifyRequest {

    @NotNull(message = "Challenge ID is required")
    private Long challengeId;

    @NotBlank(message = "Wallet address is required")
    @Pattern(regexp = "^0x[a-fA-F0-9]{40}$", message = "Invalid Ethereum wallet address format")
    private String walletAddress;

    @NotBlank(message = "Signature is required")
    @Pattern(regexp = "^0x[a-fA-F0-9]{130}$", message = "Invalid signature format: expected 65-byte hex string prefixed with 0x")
    private String signature;
}

