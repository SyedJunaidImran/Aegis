package com.aegis.auth.controller;

import com.aegis.auth.dto.*;
import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WalletControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private User testUser;
    private String jwtToken;
    private ECKeyPair walletKeyPair;
    private String walletAddress;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .email("wallet_tester_" + System.currentTimeMillis() + "@example.com")
                .fullName("Wallet Tester")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_USER)
                .build();
        testUser = userRepository.save(testUser);

        jwtToken = jwtTokenProvider.generateTokenFromUser(testUser);

        BigInteger privateKey = new BigInteger("abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 16);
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
    @DisplayName("11. Unauthenticated challenge and verification requests must return 401 Unauthorized")
    void testUnauthenticatedRequestsRejected() throws Exception {
        WalletChallengeRequest challengeRequest = new WalletChallengeRequest(walletAddress);
        mockMvc.perform(post("/api/v1/auth/wallet/challenge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(challengeRequest)))
                .andExpect(status().isUnauthorized());

        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(1L)
                .walletAddress(walletAddress)
                .signature("0x" + "a".repeat(130))
                .build();

        mockMvc.perform(post("/api/v1/auth/wallet/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyRequest)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("End-to-End: Challenge generation, EIP-191 verification, linking and profile refresh")
    void testEndToEndWalletLinkingWorkflow() throws Exception {
        // 1. Request Challenge
        WalletChallengeRequest challengeRequest = new WalletChallengeRequest(walletAddress);
        MvcResult challengeResult = mockMvc.perform(post("/api/v1/auth/wallet/challenge")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(challengeRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.challengeId").isNumber())
                .andExpect(jsonPath("$.walletAddress").value(walletAddress))
                .andExpect(jsonPath("$.message").isString())
                .andReturn();

        WalletChallengeResponse challengeResponse = objectMapper.readValue(
                challengeResult.getResponse().getContentAsString(),
                WalletChallengeResponse.class
        );

        assertNotNull(challengeResponse.getChallengeId());
        assertNotNull(challengeResponse.getMessage());

        // 2. Sign challenge message using EIP-191 personal_sign
        String signature = signMessage(challengeResponse.getMessage(), walletKeyPair);

        // 3. Verify and Link Wallet
        WalletVerifyRequest verifyRequest = WalletVerifyRequest.builder()
                .challengeId(challengeResponse.getChallengeId())
                .walletAddress(walletAddress)
                .signature(signature)
                .build();

        mockMvc.perform(post("/api/v1/auth/wallet/verify")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletAddress").value(walletAddress))
                .andExpect(jsonPath("$.user.walletAddress").value(walletAddress))
                .andExpect(jsonPath("$.linkedAt").isNotEmpty());

        // 4. Verify profile /api/v1/auth/me now reflects the linked wallet
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletAddress").value(walletAddress))
                .andExpect(jsonPath("$.email").value(testUser.getEmail()));
    }

    @Test
    @DisplayName("Attempt to link a second wallet should be rejected with 400 Bad Request")
    void testSecondWalletLinkRejected() throws Exception {
        // Link first wallet directly
        testUser.setWalletAddress(walletAddress);
        userRepository.save(testUser);

        WalletChallengeRequest challengeRequest = new WalletChallengeRequest("0x1111111111111111111111111111111111111111");
        mockMvc.perform(post("/api/v1/auth/wallet/challenge")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(challengeRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("already has a linked Ethereum wallet")));
    }
}

