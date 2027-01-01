package com.aegis.event.controller;

import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.event.dto.CreateEventRequest;
import com.aegis.event.dto.UpdateEventRequest;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private User organizer;
    private User regularBuyer;
    private User otherOrganizer;

    private String organizerToken;
    private String regularBuyerToken;
    private String otherOrganizerToken;

    private Event existingEvent;

    @BeforeEach
    void setUp() {
        long timestamp = System.currentTimeMillis();

        organizer = User.builder()
                .email("org_" + timestamp + "@example.com")
                .fullName("Organizer Olivia")
                .passwordHash("$2a$12$someHashedPasswordForMockTestingPurposes1234567890abc")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0x" + Long.toHexString(timestamp) + "000000000000000000000000000000000000".substring(0, 40 - Long.toHexString(timestamp).length()))
                .build();
        organizer = userRepository.save(organizer);
        organizerToken = jwtTokenProvider.generateTokenFromUser(organizer);

        regularBuyer = User.builder()
                .email("buyer_" + timestamp + "@example.com")
                .fullName("Buyer Bob")
                .passwordHash("$2a$12$someHashedPasswordForMockTestingPurposes1234567890abc")
                .role(Role.ROLE_USER)
                .build();
        regularBuyer = userRepository.save(regularBuyer);
        regularBuyerToken = jwtTokenProvider.generateTokenFromUser(regularBuyer);

        otherOrganizer = User.builder()
                .email("other_org_" + timestamp + "@example.com")
                .fullName("Other Organizer")
                .passwordHash("$2a$12$someHashedPasswordForMockTestingPurposes1234567890abc")
                .role(Role.ROLE_ORGANIZER)
                .build();
        otherOrganizer = userRepository.save(otherOrganizer);
        otherOrganizerToken = jwtTokenProvider.generateTokenFromUser(otherOrganizer);

        existingEvent = Event.builder()
                .organizer(organizer)
                .title("Solidity World Summit")
                .description("Decentralized developer summit.")
                .venue("Ethereum Grand Hall")
                .eventDate(Instant.now().plus(45, ChronoUnit.DAYS))
                .ticketPrice(new BigInteger("75000000000000000")) // 0.075 ETH in wei
                .maxTickets(500)
                .ticketsSold(0)
                .status(EventStatus.ACTIVE)
                .build();
        existingEvent = eventRepository.save(existingEvent);
    }

    @Test
    @DisplayName("1. Unauthenticated event creation returns 401 Unauthorized")
    void testCreateEventUnauthenticated() throws Exception {
        CreateEventRequest request = CreateEventRequest.builder()
                .title("Unauthorized Event")
                .venue("Test Venue")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(100)
                .build();

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("2. Regular user (ROLE_USER) event creation returns 403 Forbidden")
    void testCreateEventForbiddenForCustomer() throws Exception {
        CreateEventRequest request = CreateEventRequest.builder()
                .title("Customer Created Event")
                .venue("Test Venue")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(100)
                .build();

        mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + regularBuyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("3. Authenticated organizer successfully creates event (201 Created)")
    void testCreateEventSuccess() throws Exception {
        CreateEventRequest request = CreateEventRequest.builder()
                .title("Web3 Security Con 2026")
                .description("Smart contract auditing and anti-scalping conference.")
                .venue("Cyber Stadium, Berlin")
                .eventDate(Instant.now().plus(60, ChronoUnit.DAYS))
                .ticketPrice(new BigInteger("100000000000000000")) // 0.1 ETH in wei
                .maxTickets(800)
                .build();

        mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("Web3 Security Con 2026"))
                .andExpect(jsonPath("$.venue").value("Cyber Stadium, Berlin"))
                .andExpect(jsonPath("$.ticketPrice").value("100000000000000000"))
                .andExpect(jsonPath("$.maxTickets").value(800))
                .andExpect(jsonPath("$.ticketsSold").value(0))
                .andExpect(jsonPath("$.ticketsAvailable").value(800))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.organizer.id").value(organizer.getId()))
                .andExpect(jsonPath("$.organizer.fullName").value("Organizer Olivia"));
    }

    @Test
    @DisplayName("4. Publicly accessible GET /api/v1/events returns 200 OK without token")
    void testListEventsPublicAccess() throws Exception {
        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].title").value("Solidity World Summit"));
    }

    @Test
    @DisplayName("5. Publicly accessible GET /api/v1/events/{id} returns 200 OK")
    void testGetEventDetailsPublicAccess() throws Exception {
        mockMvc.perform(get("/api/v1/events/" + existingEvent.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existingEvent.getId()))
                .andExpect(jsonPath("$.title").value("Solidity World Summit"))
                .andExpect(jsonPath("$.venue").value("Ethereum Grand Hall"))
                .andExpect(jsonPath("$.organizer.email").value(organizer.getEmail()));
    }

    @Test
    @DisplayName("6. Non-existent event ID returns 404 Not Found")
    void testGetEventDetailsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/events/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("7. Owning organizer updates event details (200 OK)")
    void testUpdateEventByOwnerSuccess() throws Exception {
        UpdateEventRequest update = UpdateEventRequest.builder()
                .title("Solidity World Summit - Extended Edition")
                .venue("Metaverse Pavilion")
                .maxTickets(600)
                .build();

        mockMvc.perform(put("/api/v1/events/" + existingEvent.getId())
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existingEvent.getId()))
                .andExpect(jsonPath("$.title").value("Solidity World Summit - Extended Edition"))
                .andExpect(jsonPath("$.venue").value("Metaverse Pavilion"))
                .andExpect(jsonPath("$.maxTickets").value(600));
    }

    @Test
    @DisplayName("8. Non-owning organizer update returns 403 Forbidden")
    void testUpdateEventByNonOwnerForbidden() throws Exception {
        UpdateEventRequest update = UpdateEventRequest.builder()
                .title("Malicious Title Overwrite")
                .build();

        mockMvc.perform(put("/api/v1/events/" + existingEvent.getId())
                        .header("Authorization", "Bearer " + otherOrganizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("9. Owning organizer cancels event (200 OK)")
    void testCancelEventByOwnerSuccess() throws Exception {
        mockMvc.perform(patch("/api/v1/events/" + existingEvent.getId() + "/cancel")
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existingEvent.getId()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("10. Cancelling an already cancelled event returns 400 Bad Request")
    void testCancelAlreadyCancelledEventBadRequest() throws Exception {
        // Cancel first
        mockMvc.perform(patch("/api/v1/events/" + existingEvent.getId() + "/cancel")
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isOk());

        // Cancel again
        mockMvc.perform(patch("/api/v1/events/" + existingEvent.getId() + "/cancel")
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isBadRequest());
    }
}

