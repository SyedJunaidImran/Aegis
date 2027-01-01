package com.aegis.verification.service;

import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import com.aegis.verification.dto.EntryVerificationRequest;
import com.aegis.verification.dto.EntryVerificationResponse;
import com.aegis.verification.dto.QrPayload;
import com.aegis.verification.dto.VerificationStatus;
import com.aegis.verification.entity.UsedNonce;
import com.aegis.verification.repository.UsedNonceRepository;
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
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EntryVerificationService Unit Tests")
class EntryVerificationServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UsedNonceRepository usedNonceRepository;

    @Mock
    private BlockchainService blockchainService;

    @Mock
    private QrService qrService;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private EntryVerificationService entryVerificationService;

    private User organizer;
    private User regularUser;
    private User admin;
    private Event event;
    private Ticket ticket;
    private QrPayload validPayload;
    private String validPayloadJson;

    private final String NONCE = "1111222233334444555566667777888811112222333344445555666677778888";
    private final String OWNER_WALLET = "0x70997970C51812dc3A010C7d01b50e0d17dc79C8";
    private final String RELAYER_TX = "0x" + "c".repeat(64);

    @BeforeEach
    void setUp() throws Exception {
        organizer = User.builder()
                .id(10L)
                .email("organizer@test.com")
                .fullName("Event Organizer")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266")
                .build();

        regularUser = User.builder()
                .id(20L)
                .email("user@test.com")
                .fullName("Regular User")
                .role(Role.ROLE_USER)
                .walletAddress(OWNER_WALLET)
                .build();

        admin = User.builder()
                .id(30L)
                .email("admin@test.com")
                .fullName("Admin User")
                .role(Role.ROLE_ADMIN)
                .build();

        event = Event.builder()
                .id(100L)
                .organizer(organizer)
                .title("Aegis Tech Summit")
                .venue("Convention Hall A")
                .eventDate(Instant.now().plusSeconds(86400))
                .ticketPrice(BigInteger.valueOf(100000000000000000L))
                .maxTickets(1000)
                .ticketsSold(1)
                .status(EventStatus.ACTIVE)
                .build();

        ticket = Ticket.builder()
                .id(500L)
                .event(event)
                .owner(regularUser)
                .tokenId(1001L)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(BigInteger.valueOf(100000000000000000L))
                .transactionHash("0x" + "b".repeat(64))
                .build();

        long now = Instant.now().getEpochSecond();
        validPayload = QrPayload.builder()
                .ticketId(500L)
                .eventId(100L)
                .nonce(NONCE)
                .issuedAt(now - 5)
                .expiresAt(now + 25)
                .signature("valid_hmac_sha256_sig_hex")
                .build();

        validPayloadJson = objectMapper.writeValueAsString(validPayload);
    }

    @Nested
    @DisplayName("Valid Admission Verification")
    class ValidAdmissionTests {

        @Test
        @DisplayName("Scenario 2: Valid QR code presented within 30-second window is accepted, ticket status updates to USED, on-chain entry recorded")
        void shouldGrantAdmissionSuccessfully() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(eq(500L), eq(100L), eq(NONCE), anyLong(), anyLong(), eq("valid_hmac_sha256_sig_hex")))
                    .thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(1001L)).thenReturn(OWNER_WALLET);
            when(usedNonceRepository.existsByNonce(NONCE)).thenReturn(false);
            when(blockchainService.recordEntryOnChain(1001L)).thenReturn(RELAYER_TX);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .scannerEventId(100L)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(VerificationStatus.VALID);
            assertThat(response.isSuccess()).isTrue();
            assertThat(response.getMessage()).isEqualTo("Admission granted");
            assertThat(response.getTicketId()).isEqualTo(500L);
            assertThat(response.getTokenId()).isEqualTo(1001L);
            assertThat(response.getEventId()).isEqualTo(100L);
            assertThat(response.getEventTitle()).isEqualTo("Aegis Tech Summit");
            assertThat(response.getTransactionHash()).isEqualTo(RELAYER_TX);
            assertThat(response.getOwnerWallet()).isEqualTo(OWNER_WALLET);

            // Verify database update
            assertThat(ticket.getStatus()).isEqualTo(TicketStatus.USED);
            verify(ticketRepository).save(ticket);

            // Verify nonce was consumed
            verify(usedNonceRepository).saveAndFlush(any(UsedNonce.class));

            // Verify on-chain entry was recorded
            verify(blockchainService).recordEntryOnChain(1001L);
        }
    }

    @Nested
    @DisplayName("Expiration and Tampering Rejection")
    class ExpirationAndTamperingTests {

        @Test
        @DisplayName("Scenario 3: Expired QR code rejection - rejected with EXPIRED status, ticket remains CONFIRMED, nonce NOT consumed")
        void shouldRejectExpiredQrCode() throws Exception {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));

            long now = Instant.now().getEpochSecond();
            QrPayload expiredPayload = QrPayload.builder()
                    .ticketId(500L)
                    .eventId(100L)
                    .nonce(NONCE)
                    .issuedAt(now - 60)
                    .expiresAt(now - 10) // Expired 10 seconds ago
                    .signature("valid_sig")
                    .build();

            when(qrService.verifySignature(eq(500L), eq(100L), eq(NONCE), anyLong(), anyLong(), eq("valid_sig")))
                    .thenReturn(true);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(objectMapper.writeValueAsString(expiredPayload))
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.EXPIRED);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("expired");

            // Nonce must NOT be consumed
            verify(usedNonceRepository, never()).saveAndFlush(any());
            verify(usedNonceRepository, never()).save(any());

            // Ticket must remain CONFIRMED
            assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CONFIRMED);
            verify(ticketRepository, never()).save(any());
            verify(blockchainService, never()).recordEntryOnChain(any());
        }

        @Test
        @DisplayName("Scenario 4: Signature tampering rejection - rejected with INVALID_SIGNATURE status, nonce NOT consumed")
        void shouldRejectTamperedSignature() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(false);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.INVALID_SIGNATURE);
            assertThat(response.isSuccess()).isFalse();

            // Nonce must NOT be consumed
            verify(usedNonceRepository, never()).saveAndFlush(any());
            verify(ticketRepository, never()).save(any());
            verify(blockchainService, never()).recordEntryOnChain(any());
        }

        @Test
        @DisplayName("Should reject malformed QR payload format")
        void shouldRejectMalformedPayloadJson() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload("Not a valid json string {missing")
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.INVALID_SIGNATURE);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("format");
        }
    }

    @Nested
    @DisplayName("Replay Attack Protection Tests")
    class ReplayProtectionTests {

        @Test
        @DisplayName("Scenario 5: Replay attack rejection (sequential duplicate scan) - rejected with ALREADY_USED status, on-chain markAsUsed not called again")
        void shouldRejectSequentialDuplicateScan() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(1001L)).thenReturn(OWNER_WALLET);

            // Nonce already exists
            when(usedNonceRepository.existsByNonce(NONCE)).thenReturn(true);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.ALREADY_USED);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("already been consumed");

            verify(blockchainService, never()).recordEntryOnChain(any());
            verify(ticketRepository, never()).save(any());
        }

        @Test
        @DisplayName("Scenario 6: Concurrent replay attack protection - unique constraint violation caught and rejected with ALREADY_USED")
        void shouldProtectAgainstConcurrentReplay() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(1001L)).thenReturn(OWNER_WALLET);

            when(usedNonceRepository.existsByNonce(NONCE)).thenReturn(false);
            // Simulate concurrent thread inserting the same nonce right before this thread
            when(usedNonceRepository.saveAndFlush(any(UsedNonce.class)))
                    .thenThrow(new DataIntegrityViolationException("Unique index violation on nonce"));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.ALREADY_USED);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("concurrent gate scan detected");

            // Must NOT record on-chain or mark USED
            verify(blockchainService, never()).recordEntryOnChain(any());
            verify(ticketRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Gate, Ownership, and Ticket State Tests")
    class GateAndStateTests {

        @Test
        @DisplayName("Scenario 7: Wrong event gate rejection - ticket for Event A scanned at gate for Event B rejected with WRONG_EVENT")
        void shouldRejectWrongEventGate() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .scannerEventId(999L) // Scanner set to event #999, but ticket is for #100
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.WRONG_EVENT);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("event #100");

            verify(usedNonceRepository, never()).saveAndFlush(any());
            verify(ticketRepository, never()).save(any());
        }

        @Test
        @DisplayName("Scenario 8: On-chain ownership mismatch rejection - rejected with OWNERSHIP_MISMATCH")
        void shouldRejectOnChainOwnerMismatch() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);

            // On-chain owner is someone else!
            when(blockchainService.getOnChainTicketOwner(1001L))
                    .thenReturn("0x9999999999999999999999999999999999999999");

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.OWNERSHIP_MISMATCH);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("does not match");

            verify(usedNonceRepository, never()).saveAndFlush(any());
            verify(ticketRepository, never()).save(any());
        }

        @Test
        @DisplayName("Scenario 9: Failed relayer transaction - exception rolls back transaction, ticket not marked USED")
        void shouldHandleFailedRelayerTransaction() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(1001L)).thenReturn(OWNER_WALLET);
            when(usedNonceRepository.existsByNonce(NONCE)).thenReturn(false);

            // Relayer throws exception (reverted tx or out of gas)
            when(blockchainService.recordEntryOnChain(1001L))
                    .thenThrow(new BadRequestException("Relayer execution failed: execution reverted"));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            assertThatThrownBy(() -> entryVerificationService.verifyEntry(request, organizer.getId()))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Relayer execution failed");

            // Ticket must NOT be saved as USED
            assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CONFIRMED);
            verify(ticketRepository, never()).save(ticket);
        }

        @Test
        @DisplayName("Scenario 10: Resale ticket rejection - ticket listed for resale rejected with INVALID_TICKET")
        void shouldRejectResaleTicket() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

            ticket.setStatus(TicketStatus.RESALE);
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.INVALID_TICKET);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("resale");

            verify(usedNonceRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Scenario 11: Already used ticket rejection (DB already USED)")
        void shouldRejectAlreadyUsedInDatabase() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

            ticket.setStatus(TicketStatus.USED);
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.ALREADY_USED);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("already been used");
        }

        @Test
        @DisplayName("Scenario 11: Already used ticket rejection (on-chain isUsed == true syncs DB state)")
        void shouldRejectAlreadyUsedOnChain() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));

            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(true);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.ALREADY_USED);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("marked as used on the smart contract");

            // Database state must be synced
            assertThat(ticket.getStatus()).isEqualTo(TicketStatus.USED);
            verify(ticketRepository).save(ticket);
        }

        @Test
        @DisplayName("Scenario 14: Ticket without on-chain token ID rejected")
        void shouldRejectMissingTokenId() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

            ticket.setTokenId(null);
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.INVALID_TICKET);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("no confirmed on-chain token ID");
        }

        @Test
        @DisplayName("Scenario 15: Cancelled event ticket rejected")
        void shouldRejectCancelledEventTicket() {
            when(userRepository.findById(organizer.getId())).thenReturn(Optional.of(organizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

            event.setStatus(EventStatus.CANCELLED);
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, organizer.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.INVALID_TICKET);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.getMessage()).contains("cancelled");
        }
    }

    @Nested
    @DisplayName("Scanner Authorization Tests")
    class ScannerAuthorizationTests {

        @Test
        @DisplayName("Scenario 13: Non-organizer (ROLE_USER) rejected with 403 Forbidden")
        void shouldRejectRegularUserAsScanner() {
            when(userRepository.findById(regularUser.getId())).thenReturn(Optional.of(regularUser));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            assertThatThrownBy(() -> entryVerificationService.verifyEntry(request, regularUser.getId()))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("User does not have scanner privileges");
        }

        @Test
        @DisplayName("Scenario 13: Organizer scanning ticket for another organizer's event rejected with 403 Forbidden")
        void shouldRejectUnauthorizedOrganizerForAnotherEvent() {
            User otherOrganizer = User.builder()
                    .id(99L)
                    .email("other@test.com")
                    .role(Role.ROLE_ORGANIZER)
                    .build();

            when(userRepository.findById(otherOrganizer.getId())).thenReturn(Optional.of(otherOrganizer));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            // Event belongs to organizer (id 10L), but scanner is id 99L
            when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            assertThatThrownBy(() -> entryVerificationService.verifyEntry(request, otherOrganizer.getId()))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("Organizer is not authorized to scan tickets for this event");
        }

        @Test
        @DisplayName("Administrator (ROLE_ADMIN) allowed to scan tickets for any event")
        void shouldAllowAdminToScanAnyEvent() {
            when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
            when(qrService.verifySignature(any(), any(), any(), any(), any(), any())).thenReturn(true);
            when(ticketRepository.findById(500L)).thenReturn(Optional.of(ticket));
            when(blockchainService.isTicketUsedOnChain(1001L)).thenReturn(false);
            when(blockchainService.getOnChainTicketOwner(1001L)).thenReturn(OWNER_WALLET);
            when(usedNonceRepository.existsByNonce(NONCE)).thenReturn(false);
            when(blockchainService.recordEntryOnChain(1001L)).thenReturn(RELAYER_TX);

            EntryVerificationRequest request = EntryVerificationRequest.builder()
                    .qrPayload(validPayloadJson)
                    .build();

            EntryVerificationResponse response = entryVerificationService.verifyEntry(request, admin.getId());

            assertThat(response.getStatus()).isEqualTo(VerificationStatus.VALID);
            assertThat(response.isSuccess()).isTrue();
        }
    }
}
