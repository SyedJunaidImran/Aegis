package com.aegis.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response payload returned upon successful EIP-191 verification and wallet linking.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletLinkResponse {

    private String message;
    private String walletAddress;
    private Instant linkedAt;
    private UserResponse user;
}

