package com.aegis.verification.service;

import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.verification.dto.QrCodeResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("QrService Unit Tests")
class QrServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private BlockchainService blockchainService;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private QrService qrService;

    private User owner;
    private User anotherUser;
    private Event event;
    private Ticket validTicket;

    private final String TEST_SECRET = "super_secure_test_secret_key_minimum_32_bytes_length!";
    private final String OWNER_WALLET = "0x70997970C51812dc3A010C7d01b50e0d17dc79C8";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(qrService, "qrSecret", TEST_SECRET);
        ReflectionTestUtils.setField(qrService, "validitySeconds", 30L);

        owner = User.builder()
                .id(1L)
                .email("owner@test.com")
                .fullName("Ticket Owner")
                .role(Role.ROLE_USER)
                .walletAddress(OWNER_WALLET)
                .build();

        anotherUser = User.builder()
                .id(2L)
                .email("attacker@test.com")
                .fullName("Attacker")
                .role(Role.ROLE_USER)
                .walletAddress("0x90F79bf6EB2c4f870365E785982E1f101E93b906")
                .build();

        event = Event.builder()
                .id(10L)
                .title("Aegis Summer Festival 2026")
                .venue("Crypto Arena")
                .eventDate(Instant.now().plusSeconds(86400))
                .ticketPrice(BigInteger.valueOf(100000000000000000L))
                .maxTickets(500)
                .ticketsSold(1)
                .status(EventStatus.ACTIVE)
                .build();

        validTicket = Ticket.builder()
                .id(100L)
                .event(event)
                .owner(owner)
                .tokenId(501L)
                .transactionHash("0x" + "a".repeat(64))
                .status(TicketStatus.CONFIRMED)
                .pricePaid(BigInteger.valueOf(100000000000000000L))
                .purchasedAt(Instant.now().minusSeconds(3600))
                .build();
    }

    @Nested
    @DisplayName("Dynamic QR Generation Tests")
    class QrGenerationTests {

        @Test
        @DisplayName("Should generate valid QR code response with 30s validity, nonce, and HMAC-SHA256 signature")
        void shouldGenerateValidQrResponse() {
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));
            when(blockchainService.isTicketUsedOnChain(501L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(501L)).thenReturn(OWNER_WALLET);

            QrCodeResponse response = qrService.generateTicketQr(100L, owner.getId());

            assertThat(response).isNotNull();
            assertThat(response.getTicketId()).isEqualTo(100L);
            assertThat(response.getTokenId()).isEqualTo(501L);
            assertThat(response.getEventId()).isEqualTo(10L);
            assertThat(response.getEventTitle()).isEqualTo("Aegis Summer Festival 2026");
            assertThat(response.getValiditySeconds()).isEqualTo(30L);

            // Verify nonce format (64 hex characters = 32 bytes)
            assertThat(response.getNonce()).matches("^[0-9a-f]{64}$");

            // Verify 30-second validity window
            assertThat(response.getExpiresAt() - response.getIssuedAt()).isEqualTo(30L);

            // Verify signature format (64 hex characters)
            assertThat(response.getSignature()).matches("^[0-9a-f]{64}$");

            // Verify payload is valid JSON and signature validates
            assertThat(response.getQrPayload()).contains("\"ticketId\":100");
            boolean valid = qrService.verifySignature(
                    response.getTicketId(),
                    response.getEventId(),
                    response.getNonce(),
                    response.getIssuedAt(),
                    response.getExpiresAt(),
                    response.getSignature()
            );
            assertThat(valid).isTrue();
        }

        @Test
        @DisplayName("Should reject QR generation when requesting user is not the ticket owner")
        void shouldRejectNonOwner() {
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, anotherUser.getId()))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("Only the ticket owner can generate an entry QR code");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket does not exist")
        void shouldRejectNonExistentTicket() {
            when(ticketRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> qrService.generateTicketQr(999L, owner.getId()))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("Ticket not found");
        }

        @Test
        @DisplayName("Should reject QR generation when event is CANCELLED")
        void shouldRejectCancelledEvent() {
            event.setStatus(EventStatus.CANCELLED);
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Event has been cancelled");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket is already USED")
        void shouldRejectAlreadyUsedTicket() {
            validTicket.setStatus(TicketStatus.USED);
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Ticket has already been used for entry");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket is listed for RESALE")
        void shouldRejectResaleTicket() {
            validTicket.setStatus(TicketStatus.RESALE);
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Ticket is listed for resale and cannot be used for entry");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket status is PENDING or FAILED")
        void shouldRejectUnconfirmedTicket() {
            validTicket.setStatus(TicketStatus.PENDING);
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Ticket is not confirmed");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket lacks tokenId")
        void shouldRejectMissingTokenId() {
            validTicket.setTokenId(null);
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Ticket does not have an associated on-chain token ID");
        }

        @Test
        @DisplayName("Should reject QR generation when ticket is already marked used on-chain")
        void shouldRejectOnChainAlreadyUsed() {
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));
            when(blockchainService.isTicketUsedOnChain(501L)).thenReturn(true);

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Ticket has already been used on-chain");

            assertThat(validTicket.getStatus()).isEqualTo(TicketStatus.USED);
            verify(ticketRepository).save(validTicket);
        }

        @Test
        @DisplayName("Should reject QR generation when on-chain NFT owner mismatches user wallet")
        void shouldRejectOnChainOwnerMismatch() {
            when(ticketRepository.findById(100L)).thenReturn(Optional.of(validTicket));
            when(blockchainService.isTicketUsedOnChain(501L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(501L)).thenReturn("0x1111111111111111111111111111111111111111");

            assertThatThrownBy(() -> qrService.generateTicketQr(100L, owner.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("On-chain NFT ownership mismatch");
        }
    }

    @Nested
    @DisplayName("Signature Verification Tests")
    class SignatureVerificationTests {

        @Test
        @DisplayName("Should verify valid HMAC-SHA256 signature")
        void shouldVerifyValidSignature() {
            String nonce = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
            long issuedAt = Instant.now().getEpochSecond();
            long expiresAt = issuedAt + 30;

            String signature = qrService.calculateHmacSha256(100L, 10L, nonce, issuedAt, expiresAt);

            boolean result = qrService.verifySignature(100L, 10L, nonce, issuedAt, expiresAt, signature);
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("Should reject tampered ticketId, eventId, nonce, timestamps, or signature")
        void shouldRejectTamperedData() {
            String nonce = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
            long issuedAt = Instant.now().getEpochSecond();
            long expiresAt = issuedAt + 30;

            String signature = qrService.calculateHmacSha256(100L, 10L, nonce, issuedAt, expiresAt);

            // Tamper ticketId
            assertThat(qrService.verifySignature(101L, 10L, nonce, issuedAt, expiresAt, signature)).isFalse();

            // Tamper eventId
            assertThat(qrService.verifySignature(100L, 11L, nonce, issuedAt, expiresAt, signature)).isFalse();

            // Tamper nonce
            assertThat(qrService.verifySignature(100L, 10L, nonce.replace('a', 'b'), issuedAt, expiresAt, signature)).isFalse();

            // Tamper issuedAt
            assertThat(qrService.verifySignature(100L, 10L, nonce, issuedAt + 1, expiresAt, signature)).isFalse();

            // Tamper expiresAt
            assertThat(qrService.verifySignature(100L, 10L, nonce, issuedAt, expiresAt + 1, signature)).isFalse();

            // Tamper signature
            assertThat(qrService.verifySignature(100L, 10L, nonce, issuedAt, expiresAt, "bad" + signature.substring(3))).isFalse();
        }

        @Test
        @DisplayName("Should safely handle null parameters in signature verification")
        void shouldHandleNullParameters() {
            assertThat(qrService.verifySignature(null, 10L, "nonce", 100L, 200L, "sig")).isFalse();
            assertThat(qrService.verifySignature(100L, null, "nonce", 100L, 200L, "sig")).isFalse();
            assertThat(qrService.verifySignature(100L, 10L, null, 100L, 200L, "sig")).isFalse();
            assertThat(qrService.verifySignature(100L, 10L, "nonce", null, 200L, "sig")).isFalse();
            assertThat(qrService.verifySignature(100L, 10L, "nonce", 100L, null, "sig")).isFalse();
            assertThat(qrService.verifySignature(100L, 10L, "nonce", 100L, 200L, null)).isFalse();
        }
    }

    @Nested
    @DisplayName("QR Secret Configuration Tests")
    class SecretConfigurationTests {

        @Test
        @DisplayName("Should reject null, blank, or short QR secrets")
        void shouldRejectInvalidSecrets() {
            ReflectionTestUtils.setField(qrService, "qrSecret", null);
            assertThatThrownBy(qrService::validateConfiguration)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("QR_SECRET_KEY");

            ReflectionTestUtils.setField(qrService, "qrSecret", "   ");
            assertThatThrownBy(qrService::validateConfiguration)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("QR_SECRET_KEY");

            ReflectionTestUtils.setField(qrService, "qrSecret", "too_short_secret");
            assertThatThrownBy(qrService::validateConfiguration)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("too short");
            assertThatThrownBy(() -> qrService.calculateHmacSha256(1L, 1L, "nonce", 1L, 31L))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("too short");
        }
    }
}
