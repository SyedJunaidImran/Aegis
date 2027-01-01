package com.aegis.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Challenge response containing the formatted challenge message to sign with MetaMask/ethers.js.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletChallengeResponse {

    private Long challengeId;
    private String walletAddress;
    private String nonce;
    private String message;
    private Instant expiresAt;
}

