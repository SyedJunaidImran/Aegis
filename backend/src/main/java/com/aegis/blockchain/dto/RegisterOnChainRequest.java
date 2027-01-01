package com.aegis.blockchain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;

/**
 * Request body for registering an event on-chain via submitted transaction hash.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterOnChainRequest {

    @NotBlank(message = "Transaction hash is required")
    @Pattern(regexp = "^0x[a-fA-F0-9]{64}$", message = "Invalid transaction hash format. Must be 0x followed by 64 hexadecimal characters.")
    private String transactionHash;
}

