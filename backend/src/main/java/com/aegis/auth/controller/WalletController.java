package com.aegis.auth.controller;

import com.aegis.auth.dto.*;
import com.aegis.auth.security.UserPrincipal;
import com.aegis.auth.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller managing cryptographic Ethereum wallet challenges and EIP-191 verification.
 */
@RestController
@RequestMapping("/api/v1/auth/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    /**
     * Issues an off-chain cryptographic challenge nonce for the authenticated user and wallet address.
     */
    @PostMapping("/challenge")
    public ResponseEntity<WalletChallengeResponse> createChallenge(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody WalletChallengeRequest request) {
        WalletChallengeResponse response = walletService.generateChallenge(principal, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Verifies the EIP-191 personal_sign signature and links the wallet to the user's account.
     */
    @PostMapping("/verify")
    public ResponseEntity<WalletLinkResponse> verifyAndLink(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody WalletVerifyRequest request) {
        WalletLinkResponse response = walletService.verifyAndLinkWallet(principal, request);
        return ResponseEntity.ok(response);
    }
}

