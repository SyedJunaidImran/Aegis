package com.aegis.auth.service;

import com.aegis.auth.dto.*;
import com.aegis.auth.entity.WalletChallenge;
import com.aegis.auth.repository.WalletChallengeRepository;
import com.aegis.auth.security.UserPrincipal;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.SignatureException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Service orchestrating EIP-191 personal_sign wallet challenges and cryptographic linking.
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final Logger log = LoggerFactory.getLogger(WalletService.class);

    private static final long CHALLENGE_EXPIRATION_SECONDS = 300; // 5 minutes
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final WalletChallengeRepository walletChallengeRepository;

    /**
     * Generates a cryptographic nonce and EIP-191 formatted challenge for the authenticated user.
     */
    @Transactional
    public WalletChallengeResponse generateChallenge(UserPrincipal principal, WalletChallengeRequest request) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", principal.getId()));

        if (user.getWalletAddress() != null && !user.getWalletAddress().trim().isEmpty()) {
            throw new BadRequestException("Account already has a linked Ethereum wallet: " + user.getWalletAddress());
        }

        String normalizedSubmitted = request.getWalletAddress().trim().toLowerCase();
        String checksumAddress = Keys.toChecksumAddress(normalizedSubmitted);

        if (userRepository.existsByWalletAddress(checksumAddress)) {
            throw new BadRequestException("Wallet address is already linked to another AEGIS account");
        }

        // Generate 32-byte secure random nonce
        byte[] nonceBytes = new byte[32];
        SECURE_RANDOM.nextBytes(nonceBytes);
        String nonce = HexFormat.of().formatHex(nonceBytes);

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(CHALLENGE_EXPIRATION_SECONDS);

        String challengeMessage = buildChallengeMessage(user.getId(), user.getEmail(), checksumAddress, nonce, now, expiresAt);

        WalletChallenge challenge = WalletChallenge.builder()
                .user(user)
                .walletAddress(checksumAddress)
                .nonce(nonce)
                .message(challengeMessage)
                .consumed(false)
                .expiresAt(expiresAt)
                .createdAt(now)
                .build();

        challenge = walletChallengeRepository.save(challenge);

        log.info("Generated wallet challenge ID {} for user ID {} and wallet {}",
                challenge.getId(), user.getId(), checksumAddress);

        return WalletChallengeResponse.builder()
                .challengeId(challenge.getId())
                .walletAddress(checksumAddress)
                .nonce(nonce)
                .message(challengeMessage)
                .expiresAt(expiresAt)
                .build();
    }

    /**
     * Verifies the EIP-191 signature, atomically consumes the challenge, and links the wallet to the account.
     */
    @Transactional
    public WalletLinkResponse verifyAndLinkWallet(UserPrincipal principal, WalletVerifyRequest request) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", principal.getId()));

        if (user.getWalletAddress() != null && !user.getWalletAddress().trim().isEmpty()) {
            throw new BadRequestException("Account already has a linked Ethereum wallet: " + user.getWalletAddress());
        }

        String normalizedSubmitted = request.getWalletAddress().trim().toLowerCase();
        String checksumSubmitted = Keys.toChecksumAddress(normalizedSubmitted);

        if (userRepository.existsByWalletAddress(checksumSubmitted)) {
            throw new BadRequestException("Wallet address is already linked to another AEGIS account");
        }

        WalletChallenge challenge = walletChallengeRepository.findById(request.getChallengeId())
                .orElseThrow(() -> new BadRequestException("Invalid wallet challenge identifier"));

        // Verify challenge was issued to the requesting user
        if (!challenge.getUser().getId().equals(user.getId())) {
            throw new BadRequestException("Wallet challenge belongs to a different user account");
        }

        // Verify submitted wallet matches the challenge wallet
        if (!challenge.getWalletAddress().equalsIgnoreCase(checksumSubmitted)) {
            throw new BadRequestException("Submitted wallet address does not match the challenged wallet address");
        }

        Instant now = Instant.now();

        // Verify challenge has not expired
        if (challenge.getExpiresAt().isBefore(now)) {
            throw new BadRequestException("Wallet challenge has expired. Please request a new challenge.");
        }

        // Verify challenge has not been consumed
        if (challenge.isConsumed()) {
            throw new BadRequestException("Wallet challenge has already been used.");
        }

        // Atomic consumption preventing concurrent reuse / replay
        int updated = walletChallengeRepository.consumeChallengeAtomically(challenge.getId(), now);
        if (updated == 0) {
            throw new BadRequestException("Wallet challenge could not be consumed (already used or expired)");
        }

        // Cryptographic EIP-191 signature verification
        String recoveredAddress = recoverAddressFromSignature(challenge.getMessage(), request.getSignature());

        if (!recoveredAddress.equalsIgnoreCase(checksumSubmitted)) {
            log.warn("EIP-191 signature mismatch: recovered {} but expected {}", recoveredAddress, checksumSubmitted);
            throw new BadRequestException("Signature verification failed: recovered address does not match wallet address");
        }

        // Link verified wallet to user profile
        user.setWalletAddress(checksumSubmitted);
        user.setWalletLinkedAt(now);
        user = userRepository.save(user);

        log.info("Successfully linked wallet {} to user ID {}", checksumSubmitted, user.getId());

        return WalletLinkResponse.builder()
                .message("Ethereum wallet successfully linked to your AEGIS account")
                .walletAddress(checksumSubmitted)
                .linkedAt(now)
                .user(UserResponse.fromEntity(user))
                .build();
    }

    /**
     * Recovers the Ethereum address from an EIP-191 personal_sign signature.
     */
    public String recoverAddressFromSignature(String message, String signatureHex) {
        try {
            byte[] signatureBytes = Numeric.hexStringToByteArray(signatureHex);
            if (signatureBytes.length != 65) {
                throw new BadRequestException("Invalid signature length: expected 65 bytes");
            }

            byte[] r = Arrays.copyOfRange(signatureBytes, 0, 32);
            byte[] s = Arrays.copyOfRange(signatureBytes, 32, 64);
            byte v = signatureBytes[64];

            // Normalize v to standard Ethereum 27/28
            if (v < 27) {
                v += 27;
            }
            if (v != 27 && v != 28) {
                throw new BadRequestException("Invalid signature 'v' value: must be 27 or 28");
            }

            Sign.SignatureData signatureData = new Sign.SignatureData(v, r, s);
            byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);

            BigInteger publicKey = Sign.signedPrefixedMessageToKey(messageBytes, signatureData);
            if (publicKey == null) {
                throw new BadRequestException("Could not recover public key from signature");
            }

            String recoveredHex = "0x" + Keys.getAddress(publicKey);
            return Keys.toChecksumAddress(recoveredHex);

        } catch (SignatureException e) {
            throw new BadRequestException("Cryptographic signature verification error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Malformed signature encoding: " + e.getMessage());
        }
    }

    private String buildChallengeMessage(Long userId, String email, String walletAddress, String nonce, Instant issuedAt, Instant expiresAt) {
        return "AEGIS Ticketing Platform - Wallet Verification\n" +
                "User ID: " + userId + "\n" +
                "Email: " + email + "\n" +
                "Wallet: " + walletAddress + "\n" +
                "Nonce: " + nonce + "\n" +
                "Issued At: " + issuedAt + "\n" +
                "Expires At: " + expiresAt + "\n\n" +
                "Sign this message to link your Ethereum wallet to your AEGIS account. " +
                "This request does not trigger any blockchain transaction or gas fee.";
    }
}

