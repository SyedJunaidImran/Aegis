package com.aegis.resale.controller;

import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.blockchain.dto.ResaleListingRecord;
import com.aegis.blockchain.dto.ResalePurchaseRecord;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.resale.dto.CreateResaleListingRequest;
import com.aegis.resale.dto.PurchaseResaleRequest;
import com.aegis.resale.entity.ResaleListing;
import com.aegis.resale.entity.ResaleStatus;
import com.aegis.resale.repository.ResaleListingRepository;
import com.aegis.resale.repository.WaitlistEntryRepository;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResaleControllerIntegrationTest {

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
    private ResaleListingRepository resaleListingRepository;

    @Autowired
    private WaitlistEntryRepository waitlistEntryRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockBean
    private BlockchainService blockchainService;

    private User seller;
    private User buyer;
    private Event event;
    private Ticket ticket;
    private String sellerToken;
    private String buyerToken;

    private final String validTxHash = "0x1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
    private final BigInteger faceValue = BigInteger.valueOf(50000000000000000L); // 0.05 ETH
    private final BigInteger resalePrice = BigInteger.valueOf(45000000000000000L); // 0.045 ETH

    @BeforeEach
    void setUp() {
        seller = userRepository.save(User.builder()
                .email("seller.integration@example.com")
                .passwordHash("$2a$12$e8Yd8h.ZpXz8h6L...")
                .fullName("Seller Integration")
                .role(Role.ROLE_USER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build());

        buyer = userRepository.save(User.builder()
                .email("buyer.integration@example.com")
                .passwordHash("$2a$12$e8Yd8h.ZpXz8h6L...")
                .fullName("Buyer Integration")
                .role(Role.ROLE_USER)
                .walletAddress("0x2222222222222222222222222222222222222222")
                .build());

        sellerToken = jwtTokenProvider.generateTokenFromUser(seller);
        buyerToken = jwtTokenProvider.generateTokenFromUser(buyer);

        event = eventRepository.save(Event.builder()
                .title("Electronic Music Fest")
                .description("Top tier DJ sets")
                .venue("Stadium")
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .ticketPrice(faceValue)
                .maxTickets(200)
                .ticketsSold(200)
                .status(EventStatus.SOLD_OUT)
                .organizer(seller)
                .build());

        ticket = ticketRepository.save(Ticket.builder()
                .event(event)
                .owner(seller)
                .tokenId(501L)
                .pricePaid(faceValue)
                .transactionHash("0xaaaa1111222233334444555566667777888899990000aaaabbbbccccddddeeee")
                .status(TicketStatus.CONFIRMED)
                .purchasedAt(Instant.now().minus(2, ChronoUnit.HOURS))
                .build());
    }

    @Test
    @DisplayName("17. Unauthorized access rejection: Unauthenticated user cannot list for resale")
    void testCreateListingUnauthenticatedRejection() throws Exception {
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(resalePrice)
                .transactionHash(validTxHash)
                .build();

        mockMvc.perform(post("/api/v1/tickets/" + ticket.getId() + "/resale")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Verified seller creates official resale listing successfully")
    void testCreateListingSuccess() throws Exception {
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(resalePrice)
                .transactionHash(validTxHash)
                .build();

        ResaleListingRecord record = ResaleListingRecord.builder()
                .tokenId(501L)
                .price(resalePrice)
                .reservedBuyer(null)
                .reservedUntil(0L)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResaleListing(validTxHash, 501L, resalePrice)).thenReturn(record);

        mockMvc.perform(post("/api/v1/tickets/" + ticket.getId() + "/resale")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketId").value(ticket.getId()))
                .andExpect(jsonPath("$.tokenId").value(501))
                .andExpect(jsonPath("$.resalePrice").value(resalePrice.toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("Public can browse active resale listings")
    void testPublicBrowseResaleListings() throws Exception {
        ResaleListing listing = resaleListingRepository.save(ResaleListing.builder()
                .ticket(ticket)
                .seller(seller)
                .resalePrice(resalePrice)
                .status(ResaleStatus.ACTIVE)
                .listedAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/v1/resale")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").value(listing.getId()))
                .andExpect(jsonPath("$.content[0].resalePrice").value(resalePrice.toString()));
    }

    @Test
    @DisplayName("Verified buyer purchases official resale ticket")
    void testPurchaseResaleListingSuccess() throws Exception {
        ResaleListing listing = resaleListingRepository.save(ResaleListing.builder()
                .ticket(ticket)
                .seller(seller)
                .resalePrice(resalePrice)
                .status(ResaleStatus.ACTIVE)
                .listedAt(Instant.now())
                .build());

        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        ResalePurchaseRecord record = ResalePurchaseRecord.builder()
                .tokenId(501L)
                .sellerWallet(seller.getWalletAddress())
                .buyerWallet(buyer.getWalletAddress())
                .pricePaid(resalePrice)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResalePurchase(validTxHash, 501L, seller.getWalletAddress(), buyer.getWalletAddress(), resalePrice))
                .thenReturn(record);

        mockMvc.perform(post("/api/v1/resale/" + listing.getId() + "/purchase")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD"))
                .andExpect(jsonPath("$.buyerId").value(buyer.getId()));
    }

    @Test
    @DisplayName("Authenticated user joins FIFO waitlist and retrieves status")
    void testJoinAndCheckWaitlistStatus() throws Exception {
        mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventId").value(event.getId()))
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.status").value("WAITING"));

        mockMvc.perform(get("/api/v1/events/" + event.getId() + "/waitlist/status")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.queueAhead").value(0));
    }

    @Test
    @DisplayName("Next waitlist buyer endpoint rejects unauthenticated access with 401 Unauthorized")
    void testNextWaitlistBuyerUnauthenticatedRejection() throws Exception {
        mockMvc.perform(get("/api/v1/events/" + event.getId() + "/waitlist/next-buyer")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Next waitlist buyer endpoint rejects unrelated user with 403 Forbidden")
    void testNextWaitlistBuyerUnrelatedUserForbidden() throws Exception {
        // Buyer does not own a ticket for this event and is not organizer
        mockMvc.perform(get("/api/v1/events/" + event.getId() + "/waitlist/next-buyer")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Next waitlist buyer endpoint allows authorized event organizer to view next buyer")
    void testNextWaitlistBuyerAuthorizedOrganizerSuccess() throws Exception {
        // Buyer joins waitlist
        mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated());

        // Seller is event organizer: allowed to view next buyer
        mockMvc.perform(get("/api/v1/events/" + event.getId() + "/waitlist/next-buyer")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(buyer.getId()))
                .andExpect(jsonPath("$.walletAddress").value(buyer.getWalletAddress()))
                .andExpect(jsonPath("$.position").value(1));
    }

    @Test
    @DisplayName("HTTP integration: User A joins at pos 1, User B at pos 2, User A leaves and rejoins at pos 3")
    void testLeaveAndRejoinViaHttpIntegration() throws Exception {
        User userB = userRepository.save(User.builder()
                .email("userb.rejoin@example.com")
                .passwordHash("$2a$12$e8Yd8h.ZpXz8h6L...")
                .fullName("User B Rejoin")
                .role(Role.ROLE_USER)
                .walletAddress("0x3333333333333333333333333333333333333333")
                .build());
        String userBToken = jwtTokenProvider.generateTokenFromUser(userB);

        // 1. User A (buyer) joins waitlist -> receives position 1
        mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.status").value("WAITING"));

        // 2. User B joins waitlist -> receives position 2
        mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + userBToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(2))
                .andExpect(jsonPath("$.status").value("WAITING"));

        // 3. User A leaves waitlist -> 204 No Content
        mockMvc.perform(delete("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());

        // 4. User A rejoins waitlist -> receives position 3
        mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(3))
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    @DirtiesContext
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Concurrent HTTP integration: simultaneous authenticated joins allocate unique consecutive queue positions without duplicates")
    void testConcurrentAuthenticatedHttpWaitlistJoin() throws Exception {
        int customerCount = 5;
        List<String> tokens = new ArrayList<>();
        List<User> createdUsers = new ArrayList<>();

        for (int i = 1; i <= customerCount; i++) {
            User customer = userRepository.save(User.builder()
                    .email("concurrent.customer" + i + "@example.com")
                    .passwordHash("$2a$12$e8Yd8h.ZpXz8h6L...")
                    .fullName("Customer " + i)
                    .role(Role.ROLE_USER)
                    .walletAddress(String.format("0x%040d", i + 100))
                    .build());
            tokens.add(jwtTokenProvider.generateTokenFromUser(customer));
            createdUsers.add(customer);
        }

        ExecutorService executor = Executors.newFixedThreadPool(customerCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(customerCount);

        List<Integer> assignedPositions = Collections.synchronizedList(new ArrayList<>());
        List<Integer> statusCodes = Collections.synchronizedList(new ArrayList<>());
        List<Throwable> exceptions = Collections.synchronizedList(new ArrayList<>());

        try {
            for (String token : tokens) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        var result = mockMvc.perform(post("/api/v1/events/" + event.getId() + "/waitlist")
                                        .header("Authorization", "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON))
                                .andReturn();

                        statusCodes.add(result.getResponse().getStatus());
                        if (result.getResponse().getStatus() == 201) {
                            var json = objectMapper.readTree(result.getResponse().getContentAsString());
                            assignedPositions.add(json.get("position").asInt());
                        }
                    } catch (Throwable t) {
                        exceptions.add(t);
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            boolean completed = doneLatch.await(10, TimeUnit.SECONDS);
            assertTrue(completed, "All concurrent requests should complete within 10 seconds");
            assertTrue(exceptions.isEmpty(), "No unhandled exceptions occurred in worker threads");
            assertEquals(customerCount, statusCodes.size());
            for (int code : statusCodes) {
                assertEquals(201, code, "Every concurrent customer request must return HTTP 201 Created");
            }

            assertEquals(customerCount, assignedPositions.size());
            Collections.sort(assignedPositions);
            for (int i = 0; i < customerCount; i++) {
                assertEquals(i + 1, assignedPositions.get(i), "Positions must be unique and strictly sequential 1 through " + customerCount);
            }
        } finally {
            executor.shutdown();
            waitlistEntryRepository.deleteAll();
            userRepository.deleteAll(createdUsers);
        }
    }
}
