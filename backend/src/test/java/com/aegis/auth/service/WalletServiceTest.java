package com.aegis.auth.service;

import com.aegis.auth.dto.*;
import com.aegis.auth.entity.WalletChallenge;
import com.aegis.auth.repository.WalletChallengeRepository;
import com.aegis.auth.security.UserPrincipal;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private WalletChallengeRepository walletChallengeRepository;

    @InjectMocks
    private WalletService walletService;

    private User testUser;
    private UserPrincipal testPrincipal;
    private ECKeyPair walletKeyPair;
    private String walletAddress;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .email("alice@example.com")
                .fullName("Alice Wonderland")
                .passwordHash("hashedPassword")
                .role(Role.ROLE_USER)
                .walletAddress(null)
                .build();

        testPrincipal = UserPrincipal.create(testUser);

        // Deterministic test Ethereum keypair
        BigInteger privateKey = new BigInteger("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 16);
        walletKeyPair = ECKeyPair.create(privateKey);
        walletAddress = Keys.toChecksumAddress("0x" + Keys.getAddress(walletKeyPair));
    }

    private String signMessage(String message, ECKeyPair keyPair) {
        byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
        Sign.SignatureData signatureData = Sign.signPrefixedMessage(messageBytes, keyPair);

        byte[] signatureBytes = new byte[65];
        System.arraycopy(signatureData.getR(), 0, signatureBytes, 0, 32);
        System.arraycopy(signatureData.getS(), 0, signatureBytes, 32, 32);
        signatureBytes[64] = signatureData.getV()[0];
        return Numeric.toHexString(signatureBytes);
    }

    @Test
    @DisplayName("1. Successful challenge generation")
    void testSuccessfulChallengeGeneration() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.save(any(WalletChallenge.class))).thenAnswer(invocation -> {
            WalletChallenge c = invocation.getArgument(0);
            c.setId(100L);
            return c;
        });

        WalletChallengeRequest request = new WalletChallengeRequest(walletAddress);
        WalletChallengeResponse response = walletService.generateChallenge(testPrincipal, request);

        assertNotNull(response);
        assertEquals(100L, response.getChallengeId());
        assertEquals(walletAddress, response.getWalletAddress());
        assertNotNull(response.getNonce());
        assertNotNull(response.getMessage());
        assertTrue(response.getMessage().contains(walletAddress));
        assertTrue(response.getExpiresAt().isAfter(Instant.now()));
    }

    @Test
    @DisplayName("2. Successful EIP-191 signature verification and 3. Correct wallet linking")
    void testSuccessfulSignatureVerificationAndWalletLinking() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiresAt)
                .build();

        String signature = signMessage(message, walletKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));
        when(walletChallengeRepository.consumeChallengeAtomically(eq(200L), any(Instant.class))).thenReturn(1);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        WalletLinkResponse response = walletService.verifyAndLinkWallet(testPrincipal, verifyRequest);

        assertNotNull(response);
        assertEquals(walletAddress, response.getWalletAddress());
        assertNotNull(response.getLinkedAt());
        assertEquals(walletAddress, testUser.getWalletAddress());
        assertNotNull(testUser.getWalletLinkedAt());
        verify(userRepository, times(1)).save(testUser);
    }

    @Test
    @DisplayName("4. Invalid signature rejection (corrupted signature)")
    void testInvalidSignatureRejection() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiresAt)
                .build();

        // Corrupted / invalid signature
        String validSignature = signMessage(message, walletKeyPair);
        String corruptedSignature = validSignature.substring(0, validSignature.length() - 4) + "ffff";

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));
        when(walletChallengeRepository.consumeChallengeAtomically(eq(200L), any(Instant.class))).thenReturn(1);

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(corruptedSignature)
                .build();

        assertThrows(BadRequestException.class, () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
    }

    @Test
    @DisplayName("5. Signature from a different wallet rejection")
    void testSignatureFromDifferentWalletRejection() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiresAt)
                .build();

        // Sign using a completely different private key / wallet
        BigInteger otherPrivateKey = new BigInteger("9876543210987654321098765432109876543210987654321098765432109876", 16);
        ECKeyPair otherKeyPair = ECKeyPair.create(otherPrivateKey);
        String otherSignature = signMessage(message, otherKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));
        when(walletChallengeRepository.consumeChallengeAtomically(eq(200L), any(Instant.class))).thenReturn(1);

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(otherSignature)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
        assertTrue(ex.getMessage().contains("recovered address does not match"));
    }

    @Test
    @DisplayName("6. Expired challenge rejection")
    void testExpiredChallengeRejection() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiredTime = Instant.now().minusSeconds(60); // 1 minute in the past

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiredTime)
                .build();

        String signature = signMessage(message, walletKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
        assertTrue(ex.getMessage().contains("expired"));
    }

    @Test
    @DisplayName("7. Reused challenge rejection")
    void testReusedChallengeRejection() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(true) // already consumed
                .expiresAt(expiresAt)
                .build();

        String signature = signMessage(message, walletKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
        assertTrue(ex.getMessage().contains("already been used"));
    }

    @Test
    @DisplayName("8. Challenge belonging to another user rejection")
    void testChallengeBelongingToAnotherUserRejection() {
        User bob = User.builder().id(2L).email("bob@example.com").build();
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(bob) // Issued to Bob, not Alice
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiresAt)
                .build();

        String signature = signMessage(message, walletKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
        assertTrue(ex.getMessage().contains("different user account"));
    }

    @Test
    @DisplayName("9. Wallet already linked to another account rejection")
    void testWalletAlreadyLinkedToAnotherAccountRejection() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(true);

        WalletChallengeRequest request = new WalletChallengeRequest(walletAddress);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.generateChallenge(testPrincipal, request));
        assertTrue(ex.getMessage().contains("already linked to another"));
    }

    @Test
    @DisplayName("10. Attempt to link a second wallet to the same account rejection")
    void testAttemptToLinkSecondWalletRejection() {
        testUser.setWalletAddress("0x1111111111111111111111111111111111111111");

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

        WalletChallengeRequest request = new WalletChallengeRequest(walletAddress);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.generateChallenge(testPrincipal, request));
        assertTrue(ex.getMessage().contains("Account already has a linked Ethereum wallet"));
    }

    @Test
    @DisplayName("12. Concurrent challenge consumption rejection")
    void testConcurrentChallengeConsumptionRejection() {
        String message = "AEGIS Ticketing Platform - Wallet Verification\nNonce: 123456";
        Instant expiresAt = Instant.now().plusSeconds(300);

        WalletChallenge challenge = WalletChallenge.builder()
                .id(200L)
                .user(testUser)
                .walletAddress(walletAddress)
                .nonce("123456")
                .message(message)
                .consumed(false)
                .expiresAt(expiresAt)
                .build();

        String signature = signMessage(message, walletKeyPair);

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.existsByWalletAddress(walletAddress)).thenReturn(false);
        when(walletChallengeRepository.findById(200L)).thenReturn(Optional.of(challenge));
        // Simulate race condition: atomic update returns 0 because another concurrent thread already consumed it
        when(walletChallengeRepository.consumeChallengeAtomically(eq(200L), any(Instant.class))).thenReturn(0);

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(200L)
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> walletService.verifyAndLinkWallet(testPrincipal, verifyRequest));
        assertTrue(ex.getMessage().contains("could not be consumed"));
    }
}

