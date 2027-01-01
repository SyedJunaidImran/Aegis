package com.aegis.ticket.controller;

import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.blockchain.dto.PurchaseTicketRequest;
import com.aegis.blockchain.dto.RegisterOnChainRequest;
import com.aegis.blockchain.dto.TicketMintRecord;
import com.aegis.blockchain.dto.EventRegistrationRecord;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TicketControllerIntegrationTest {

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
    private JwtTokenProvider jwtTokenProvider;

    @MockBean
    private BlockchainService blockchainService;

    private User organizer;
    private User buyer;
    private User otherBuyer;

    private String organizerToken;
    private String buyerToken;
    private String otherBuyerToken;

    private Event activeEvent;
    private final String buyerWallet = "0x2222222222222222222222222222222222222222";
    private final String validTxHash = "0x1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";

    @BeforeEach
    void setUp() {
        long timestamp = System.currentTimeMillis();

        organizer = User.builder()
                .email("org_" + timestamp + "@example.com")
                .fullName("Organizer Olivia")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();
        organizer = userRepository.save(organizer);
        organizerToken = jwtTokenProvider.generateTokenFromUser(organizer);

        buyer = User.builder()
                .email("buyer_" + timestamp + "@example.com")
                .fullName("Buyer Bob")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_USER)
                .walletAddress(buyerWallet)
                .build();
        buyer = userRepository.save(buyer);
        buyerToken = jwtTokenProvider.generateTokenFromUser(buyer);

        otherBuyer = User.builder()
                .email("other_" + timestamp + "@example.com")
                .fullName("Other Otto")
                .passwordHash("$2a$12$dummyHashForTestingPurposes1234567890abcdefghijklmno")
                .role(Role.ROLE_USER)
                .walletAddress("0x3333333333333333333333333333333333333333")
                .build();
        otherBuyer = userRepository.save(otherBuyer);
        otherBuyerToken = jwtTokenProvider.generateTokenFromUser(otherBuyer);

        activeEvent = Event.builder()
                .organizer(organizer)
                .title("Ethereum Dev Summit 2026")
                .venue("Berlin Congress Hall")
                .eventDate(Instant.now().plus(40, ChronoUnit.DAYS))
                .ticketPrice(new BigInteger("50000000000000000")) // 0.05 ETH
                .maxTickets(100)
                .ticketsSold(0)
                .status(EventStatus.ACTIVE)
                .build();
        activeEvent = eventRepository.save(activeEvent);
    }

    @Test
    @DisplayName("1. Unauthenticated ticket purchase returns 401 Unauthorized")
    void testPurchaseTicketUnauthenticated() throws Exception {
        PurchaseTicketRequest request = new PurchaseTicketRequest(validTxHash);

        mockMvc.perform(post("/api/v1/events/" + activeEvent.getId() + "/tickets/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("2. Successful ticket purchase flow after verified on-chain mint")
    void testPurchaseTicketSuccess() throws Exception {
        TicketMintRecord mintRecord = TicketMintRecord.builder()
                .tokenId(77L)
                .eventId(activeEvent.getId())
                .buyerWallet(buyerWallet)
                .pricePaid(activeEvent.getTicketPrice())
                .transactionHash(validTxHash)
                .build();

        when(blockchainService.verifyTicketMint(eq(validTxHash), eq(activeEvent.getId()), eq(buyerWallet), eq(activeEvent.getTicketPrice())))
                .thenReturn(mintRecord);

        PurchaseTicketRequest request = new PurchaseTicketRequest(validTxHash);

        mockMvc.perform(post("/api/v1/events/" + activeEvent.getId() + "/tickets/purchase")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.tokenId").value(77))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.pricePaid").value(activeEvent.getTicketPrice().toString()))
                .andExpect(jsonPath("$.transactionHash").value(validTxHash))
                .andExpect(jsonPath("$.ownerId").value(buyer.getId()));
    }

    @Test
    @DisplayName("3. Duplicate transaction purchase returns 400 Bad Request")
    void testPurchaseTicketDuplicateTx() throws Exception {
        // Create an existing ticket with the same txHash
        Ticket existingTicket = Ticket.builder()
                .event(activeEvent)
                .owner(buyer)
                .tokenId(1L)
                .transactionHash(validTxHash)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(activeEvent.getTicketPrice())
                .purchasedAt(Instant.now())
                .build();
        ticketRepository.save(existingTicket);

        PurchaseTicketRequest request = new PurchaseTicketRequest(validTxHash);

        mockMvc.perform(post("/api/v1/events/" + activeEvent.getId() + "/tickets/purchase")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("4. User can retrieve their purchased tickets via GET /api/v1/tickets/me")
    void testGetMyTickets() throws Exception {
        Ticket ticket = Ticket.builder()
                .event(activeEvent)
                .owner(buyer)
                .tokenId(88L)
                .transactionHash(validTxHash)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(activeEvent.getTicketPrice())
                .purchasedAt(Instant.now())
                .build();
        ticketRepository.save(ticket);

        mockMvc.perform(get("/api/v1/tickets/me")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].tokenId").value(88))
                .andExpect(jsonPath("$.content[0].ownerEmail").value(buyer.getEmail()));
    }

    @Test
    @DisplayName("5. Accessing another user's ticket returns 403 Forbidden")
    void testGetTicketByIdForbiddenForNonOwner() throws Exception {
        Ticket ticket = Ticket.builder()
                .event(activeEvent)
                .owner(buyer)
                .tokenId(99L)
                .transactionHash(validTxHash)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(activeEvent.getTicketPrice())
                .purchasedAt(Instant.now())
                .build();
        ticket = ticketRepository.save(ticket);

        // otherBuyer attempts to view buyer's ticket
        mockMvc.perform(get("/api/v1/tickets/" + ticket.getId())
                        .header("Authorization", "Bearer " + otherBuyerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("6. Owning organizer registers event on-chain (200 OK)")
    void testRegisterEventOnChainSuccess() throws Exception {
        EventRegistrationRecord record = EventRegistrationRecord.builder()
                .eventId(activeEvent.getId())
                .organizerWallet(organizer.getWalletAddress())
                .maxTickets(activeEvent.getMaxTickets())
                .ticketPrice(activeEvent.getTicketPrice())
                .transactionHash(validTxHash)
                .build();

        when(blockchainService.verifyEventRegistration(eq(validTxHash), eq(activeEvent.getId()), eq(organizer.getWalletAddress())))
                .thenReturn(record);

        RegisterOnChainRequest request = new RegisterOnChainRequest(validTxHash);

        mockMvc.perform(post("/api/v1/events/" + activeEvent.getId() + "/register-on-chain")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(activeEvent.getId()))
                .andExpect(jsonPath("$.blockchainEventId").value(validTxHash));
    }
}

