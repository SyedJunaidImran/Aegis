package com.aegis.verification.controller;

import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.blockchain.service.BlockchainService;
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
import com.aegis.verification.dto.QrCodeResponse;
import com.aegis.verification.dto.QrPayload;
import com.aegis.verification.dto.VerificationStatus;
import com.aegis.verification.repository.UsedNonceRepository;
import com.aegis.verification.service.QrService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EntryVerificationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private UsedNonceRepository usedNonceRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private QrService qrService;

    @MockBean
    private BlockchainService blockchainService;

    private User organizer;
    private User attendee;
    private User otherUser;

    private String organizerToken;
    private String attendeeToken;
    private String otherUserToken;

    private Event event;
    private Ticket ticket;

    private final String ATTENDEE_WALLET = "0x70997970C51812dc3A010C7d01b50e0d17dc79C8";
    private final String RELAYER_TX = "0x" + "d".repeat(64);

    @BeforeEach
    void setUp() {
        long timestamp = System.currentTimeMillis();

        organizer = User.builder()
                .email("organizer_" + timestamp + "@example.com")
                .fullName("Gate Master Organizer")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();
        organizer = userRepository.save(organizer);
        organizerToken = jwtTokenProvider.generateTokenFromUser(organizer);

        attendee = User.builder()
                .email("attendee_" + timestamp + "@example.com")
                .fullName("Alice Attendee")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_USER)
                .walletAddress(ATTENDEE_WALLET)
                .build();
        attendee = userRepository.save(attendee);
        attendeeToken = jwtTokenProvider.generateTokenFromUser(attendee);

        otherUser = User.builder()
                .email("other_" + timestamp + "@example.com")
                .fullName("Other User")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_USER)
                .walletAddress("0x90F79bf6EB2c4f870365E785982E1f101E93b906")
                .build();
        otherUser = userRepository.save(otherUser);
        otherUserToken = jwtTokenProvider.generateTokenFromUser(otherUser);

        event = Event.builder()
                .organizer(organizer)
                .title("Aegis Dynamic Admission Summit 2026")
                .venue("Cyber Security Dome")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(100000000000000000L))
                .maxTickets(200)
                .ticketsSold(1)
                .status(EventStatus.ACTIVE)
                .build();
        event = eventRepository.save(event);

        ticket = Ticket.builder()
                .event(event)
                .owner(attendee)
                .tokenId(888L)
                .pricePaid(BigInteger.valueOf(100000000000000000L))
                .status(TicketStatus.CONFIRMED)
                .transactionHash("0x" + "e".repeat(64))
                .purchasedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .build();
        ticket = ticketRepository.save(ticket);
    }

    @Test
    @DisplayName("POST /api/v1/tickets/{ticketId}/qr - Attendee successfully generates dynamic QR code")
    void attendeeCanGenerateDynamicQrCode() throws Exception {
        when(blockchainService.isTicketUsedOnChain(888L)).thenReturn(false);
        when(blockchainService.getOnChainTicketOwner(888L)).thenReturn(ATTENDEE_WALLET);

        MvcResult result = mockMvc.perform(post("/api/v1/tickets/" + ticket.getId() + "/qr")
                        .header("Authorization", "Bearer " + attendeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value(ticket.getId()))
                .andExpect(jsonPath("$.tokenId").value(888))
                .andExpect(jsonPath("$.eventId").value(event.getId()))
                .andExpect(jsonPath("$.eventTitle").value("Aegis Dynamic Admission Summit 2026"))
                .andExpect(jsonPath("$.validitySeconds").value(30))
                .andExpect(jsonPath("$.nonce").isString())
                .andExpect(jsonPath("$.signature").isString())
                .andExpect(jsonPath("$.qrPayload").isString())
                .andReturn();

        QrCodeResponse response = objectMapper.readValue(result.getResponse().getContentAsString(), QrCodeResponse.class);
        assertThat(response.getExpiresAt() - response.getIssuedAt()).isEqualTo(30L);
    }

    @Test
    @DisplayName("POST /api/v1/tickets/{ticketId}/qr - Non-owner rejected with 403 Forbidden")
    void nonOwnerCannotGenerateQrCode() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/" + ticket.getId() + "/qr")
                        .header("Authorization", "Bearer " + otherUserToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/v1/tickets/{ticketId}/qr - Unauthenticated request rejected with 401 Unauthorized")
    void unauthenticatedCannotGenerateQrCode() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/" + ticket.getId() + "/qr"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/v1/entry/verify - Organizer verifies valid QR code, admission granted, relayer called")
    void organizerVerifiesValidQrAdmission() throws Exception {
        when(blockchainService.isTicketUsedOnChain(888L)).thenReturn(false);
        when(blockchainService.getOnChainTicketOwner(888L)).thenReturn(ATTENDEE_WALLET);
        when(blockchainService.recordEntryOnChain(888L)).thenReturn(RELAYER_TX);

        QrCodeResponse qrCodeResponse = qrService.generateTicketQr(ticket.getId(), attendee.getId());

        EntryVerificationRequest request = EntryVerificationRequest.builder()
                .qrPayload(qrCodeResponse.getQrPayload())
                .scannerEventId(event.getId())
                .build();

        mockMvc.perform(post("/api/v1/entry/verify")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Admission granted"))
                .andExpect(jsonPath("$.ticketId").value(ticket.getId()))
                .andExpect(jsonPath("$.tokenId").value(888))
                .andExpect(jsonPath("$.transactionHash").value(RELAYER_TX));

        // Verify ticket marked USED in database
        Ticket updatedTicket = ticketRepository.findById(ticket.getId()).orElseThrow();
        assertThat(updatedTicket.getStatus()).isEqualTo(TicketStatus.USED);

        // Verify nonce is stored in used_nonces
        assertThat(usedNonceRepository.existsByNonce(qrCodeResponse.getNonce())).isTrue();
    }

    @Test
    @DisplayName("POST /api/v1/entry/verify - Expired QR code rejected with EXPIRED status")
    void expiredQrCodeRejected() throws Exception {
        long pastEpoch = Instant.now().minus(60, ChronoUnit.SECONDS).getEpochSecond();
        String nonce = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        long issuedAt = pastEpoch - 30;
        long expiresAt = pastEpoch;
        String signature = qrService.calculateHmacSha256(ticket.getId(), event.getId(), nonce, issuedAt, expiresAt);

        QrPayload expiredPayload = QrPayload.builder()
                .ticketId(ticket.getId())
                .eventId(event.getId())
                .nonce(nonce)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .signature(signature)
                .build();

        EntryVerificationRequest request = EntryVerificationRequest.builder()
                .qrPayload(objectMapper.writeValueAsString(expiredPayload))
                .build();

        mockMvc.perform(post("/api/v1/entry/verify")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.success").value(false));

        // Ticket must remain CONFIRMED
        Ticket unchangedTicket = ticketRepository.findById(ticket.getId()).orElseThrow();
        assertThat(unchangedTicket.getStatus()).isEqualTo(TicketStatus.CONFIRMED);
    }

    @Test
    @DisplayName("POST /api/v1/entry/verify - Sequential duplicate scan rejected with ALREADY_USED")
    void sequentialDuplicateScanRejected() throws Exception {
        when(blockchainService.isTicketUsedOnChain(888L)).thenReturn(false);
        when(blockchainService.getOnChainTicketOwner(888L)).thenReturn(ATTENDEE_WALLET);
        when(blockchainService.recordEntryOnChain(888L)).thenReturn(RELAYER_TX);

        QrCodeResponse qrCodeResponse = qrService.generateTicketQr(ticket.getId(), attendee.getId());

        EntryVerificationRequest request = EntryVerificationRequest.builder()
                .qrPayload(qrCodeResponse.getQrPayload())
                .build();

        // First scan succeeds
        mockMvc.perform(post("/api/v1/entry/verify")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"));

        // Second scan of SAME payload rejected
        mockMvc.perform(post("/api/v1/entry/verify")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALREADY_USED"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /api/v1/entry/verify - Regular attendee (ROLE_USER) cannot access gate scanner (403 Forbidden)")
    void regularUserCannotAccessScannerEndpoint() throws Exception {
        EntryVerificationRequest request = EntryVerificationRequest.builder()
                .qrPayload("{}")
                .build();

        mockMvc.perform(post("/api/v1/entry/verify")
                        .header("Authorization", "Bearer " + attendeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
