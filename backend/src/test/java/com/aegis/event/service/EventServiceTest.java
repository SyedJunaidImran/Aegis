package com.aegis.event.service;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.blockchain.dto.EventRegistrationRecord;
import com.aegis.blockchain.dto.RegisterOnChainRequest;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.dto.CreateEventRequest;
import com.aegis.event.dto.EventResponse;
import com.aegis.event.dto.UpdateEventRequest;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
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
import org.springframework.data.domain.*;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BlockchainService blockchainService;

    @InjectMocks
    private EventService eventService;

    private User organizerUser;
    private User regularUser;
    private User adminUser;
    private User otherOrganizer;

    private UserPrincipal organizerPrincipal;
    private UserPrincipal regularPrincipal;
    private UserPrincipal adminPrincipal;
    private UserPrincipal otherOrganizerPrincipal;

    private Event testEvent;

    @BeforeEach
    void setUp() {
        organizerUser = User.builder()
                .id(10L)
                .email("organizer@aegis.com")
                .fullName("Ollie Organizer")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();
        organizerPrincipal = UserPrincipal.create(organizerUser);

        regularUser = User.builder()
                .id(20L)
                .email("buyer@aegis.com")
                .fullName("Bella Buyer")
                .role(Role.ROLE_USER)
                .build();
        regularPrincipal = UserPrincipal.create(regularUser);

        adminUser = User.builder()
                .id(30L)
                .email("admin@aegis.com")
                .fullName("Adam Admin")
                .role(Role.ROLE_ADMIN)
                .build();
        adminPrincipal = UserPrincipal.create(adminUser);

        otherOrganizer = User.builder()
                .id(40L)
                .email("other@aegis.com")
                .fullName("Oscar Other")
                .role(Role.ROLE_ORGANIZER)
                .build();
        otherOrganizerPrincipal = UserPrincipal.create(otherOrganizer);

        testEvent = Event.builder()
                .id(100L)
                .organizer(organizerUser)
                .title("Crypto Music Festival 2026")
                .description("Premier decentralized festival.")
                .venue("Crypto Arena")
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .ticketPrice(new BigInteger("50000000000000000")) // 0.05 ETH in wei
                .maxTickets(1000)
                .ticketsSold(0)
                .status(EventStatus.ACTIVE)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("1. Successful event creation by authenticated organizer")
    void testCreateEventSuccess() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> {
            Event e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Crypto Music Festival 2026")
                .description("Premier decentralized festival.")
                .venue("Crypto Arena")
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .ticketPrice(new BigInteger("50000000000000000"))
                .maxTickets(1000)
                .build();

        EventResponse response = eventService.createEvent(organizerPrincipal, request);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("Crypto Music Festival 2026", response.getTitle());
        assertEquals("Crypto Arena", response.getVenue());
        assertEquals(EventStatus.ACTIVE, response.getStatus());
        assertEquals(new BigInteger("50000000000000000"), response.getTicketPrice());
        assertEquals(1000, response.getMaxTickets());
        assertEquals(0, response.getTicketsSold());
        assertEquals(10L, response.getOrganizer().getId());
    }

    @Test
    @DisplayName("2. Event creation by admin succeeds")
    void testCreateEventByAdminSuccess() {
        when(userRepository.findById(30L)).thenReturn(Optional.of(adminUser));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> {
            Event e = inv.getArgument(0);
            e.setId(101L);
            return e;
        });

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Admin Keynote")
                .venue("Main Auditorium")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.ZERO)
                .maxTickets(200)
                .build();

        EventResponse response = eventService.createEvent(adminPrincipal, request);
        assertNotNull(response);
        assertEquals(101L, response.getId());
        assertEquals(EventStatus.ACTIVE, response.getStatus());
    }

    @Test
    @DisplayName("3. Regular user (ROLE_USER) cannot create events")
    void testCreateEventByRegularUserForbidden() {
        when(userRepository.findById(20L)).thenReturn(Optional.of(regularUser));

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Unauthorized Event")
                .venue("Secret Venue")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(50)
                .build();

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> eventService.createEvent(regularPrincipal, request));
        assertTrue(ex.getMessage().contains("Only registered organizers or administrators"));
    }

    @Test
    @DisplayName("4. Reject past event dates")
    void testCreateEventPastDateRejected() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Past Event")
                .venue("Old Arena")
                .eventDate(Instant.now().minus(1, ChronoUnit.DAYS)) // in the past
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(100)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.createEvent(organizerPrincipal, request));
        assertTrue(ex.getMessage().contains("Event date must be in the future"));
    }

    @Test
    @DisplayName("5. Reject negative ticket prices")
    void testCreateEventNegativePriceRejected() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Negative Price Event")
                .venue("Arena")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(-500))
                .maxTickets(100)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.createEvent(organizerPrincipal, request));
        assertTrue(ex.getMessage().contains("Ticket price cannot be negative"));
    }

    @Test
    @DisplayName("6. Reject invalid capacities (<= 0)")
    void testCreateEventInvalidCapacityRejected() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Zero Capacity Event")
                .venue("Arena")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(0)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.createEvent(organizerPrincipal, request));
        assertTrue(ex.getMessage().contains("Capacity must be a positive integer"));
    }

    @Test
    @DisplayName("7. Reject invalid initial status")
    void testCreateEventInvalidInitialStatusRejected() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        CreateEventRequest request = CreateEventRequest.builder()
                .title("Cancelled Event")
                .venue("Arena")
                .eventDate(Instant.now().plus(10, ChronoUnit.DAYS))
                .ticketPrice(BigInteger.valueOf(1000))
                .maxTickets(100)
                .status(EventStatus.CANCELLED)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.createEvent(organizerPrincipal, request));
        assertTrue(ex.getMessage().contains("Initial event status must be DRAFT or ACTIVE"));
    }

    @Test
    @DisplayName("8. List events with pagination")
    void testListEventsPagination() {
        Page<Event> page = new PageImpl<>(List.of(testEvent));
        when(eventRepository.findByStatusIn(anyCollection(), any(Pageable.class))).thenReturn(page);

        Page<EventResponse> result = eventService.listEvents(null, null, PageRequest.of(0, 10));

        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals("Crypto Music Festival 2026", result.getContent().get(0).getTitle());
    }

    @Test
    @DisplayName("9. Get event details by ID")
    void testGetEventDetailsSuccess() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        EventResponse response = eventService.getEventById(100L);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("Crypto Music Festival 2026", response.getTitle());
    }

    @Test
    @DisplayName("10. Get event details not found (404)")
    void testGetEventDetailsNotFound() {
        when(eventRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> eventService.getEventById(999L));
    }

    @Test
    @DisplayName("11. Update event by owning organizer")
    void testUpdateEventByOwnerSuccess() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateEventRequest update = UpdateEventRequest.builder()
                .title("Updated Festival Title")
                .venue("Updated Arena")
                .maxTickets(1200)
                .build();

        EventResponse response = eventService.updateEvent(organizerPrincipal, 100L, update);

        assertEquals("Updated Festival Title", response.getTitle());
        assertEquals("Updated Arena", response.getVenue());
        assertEquals(1200, response.getMaxTickets());
    }

    @Test
    @DisplayName("12. Update event by admin succeeds")
    void testUpdateEventByAdminSuccess() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateEventRequest update = UpdateEventRequest.builder()
                .title("Admin Moderated Title")
                .build();

        EventResponse response = eventService.updateEvent(adminPrincipal, 100L, update);
        assertEquals("Admin Moderated Title", response.getTitle());
    }

    @Test
    @DisplayName("13. Unauthorized update by different organizer rejected (403)")
    void testUpdateEventByDifferentOrganizerForbidden() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        UpdateEventRequest update = UpdateEventRequest.builder()
                .title("Hijacked Title")
                .build();

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> eventService.updateEvent(otherOrganizerPrincipal, 100L, update));
        assertTrue(ex.getMessage().contains("You do not have permission to modify"));
    }

    @Test
    @DisplayName("14. Reject capacity reduction below tickets sold")
    void testUpdateCapacityBelowTicketsSoldRejected() {
        testEvent.setTicketsSold(50);
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        UpdateEventRequest update = UpdateEventRequest.builder()
                .maxTickets(40) // Less than ticketsSold (50)
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.updateEvent(organizerPrincipal, 100L, update));
        assertTrue(ex.getMessage().contains("Cannot reduce event capacity (40) below already sold tickets (50)"));
    }

    @Test
    @DisplayName("15. Reject ticket price change after tickets have been sold")
    void testUpdateTicketPriceAfterTicketsSoldRejected() {
        testEvent.setTicketsSold(10);
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        UpdateEventRequest update = UpdateEventRequest.builder()
                .ticketPrice(new BigInteger("90000000000000000")) // new price
                .build();

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.updateEvent(organizerPrincipal, 100L, update));
        assertTrue(ex.getMessage().contains("Cannot modify ticket price after tickets have been sold"));
    }

    @Test
    @DisplayName("16. Cancel event by owning organizer")
    void testCancelEventSuccess() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.cancelEvent(organizerPrincipal, 100L);

        assertEquals(EventStatus.CANCELLED, response.getStatus());
        verify(eventRepository, times(1)).save(testEvent);
    }

    @Test
    @DisplayName("17. Reject cancelling an already cancelled event")
    void testCancelAlreadyCancelledEventRejected() {
        testEvent.setStatus(EventStatus.CANCELLED);
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.cancelEvent(organizerPrincipal, 100L));
        assertTrue(ex.getMessage().contains("already cancelled"));
    }

    @Test
    @DisplayName("18. Reject cancelling an already completed event")
    void testCancelCompletedEventRejected() {
        testEvent.setStatus(EventStatus.COMPLETED);
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.cancelEvent(organizerPrincipal, 100L));
        assertTrue(ex.getMessage().contains("already been completed"));
    }

    @Test
    @DisplayName("19. Successful on-chain event registration by owning organizer")
    void testRegisterEventOnChainSuccess() {
        String txHash = "0x1111111111111111111111111111111111111111111111111111111111111111";
        testEvent.setStatus(EventStatus.DRAFT);
        testEvent.setBlockchainEventId(null);

        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));
        when(eventRepository.findByBlockchainEventId(txHash)).thenReturn(Optional.empty());

        EventRegistrationRecord record = EventRegistrationRecord.builder()
                .eventId(100L)
                .organizerWallet(organizerUser.getWalletAddress())
                .maxTickets(1000)
                .ticketPrice(testEvent.getTicketPrice())
                .transactionHash(txHash)
                .build();
        when(blockchainService.verifyEventRegistration(eq(txHash), eq(100L), eq(organizerUser.getWalletAddress())))
                .thenReturn(record);
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.registerEventOnChain(organizerPrincipal, 100L, new RegisterOnChainRequest(txHash));

        assertNotNull(response);
        assertEquals(txHash, response.getBlockchainEventId());
        assertEquals(EventStatus.ACTIVE, response.getStatus());
        verify(eventRepository, times(1)).save(testEvent);
    }

    @Test
    @DisplayName("20. Unauthorized on-chain registration attempt by different organizer")
    void testRegisterEventOnChainDifferentOrganizerForbidden() {
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> eventService.registerEventOnChain(otherOrganizerPrincipal, 100L, new RegisterOnChainRequest("0x1111111111111111111111111111111111111111111111111111111111111111")));
        assertTrue(ex.getMessage().contains("You do not have permission to register on-chain"));
    }

    @Test
    @DisplayName("21. Reject on-chain registration if organizer has no linked wallet")
    void testRegisterEventOnChainOrganizerNoWalletRejected() {
        organizerUser.setWalletAddress(null);
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.registerEventOnChain(organizerPrincipal, 100L, new RegisterOnChainRequest("0x1111111111111111111111111111111111111111111111111111111111111111")));
        assertTrue(ex.getMessage().contains("must link a verified Ethereum wallet"));
    }

    @Test
    @DisplayName("22. Duplicate event registration prevention when already registered on-chain")
    void testRegisterEventOnChainDuplicatePrevented() {
        testEvent.setBlockchainEventId("0xexistingtxhash1111111111111111111111111111111111111111111111111111");
        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.registerEventOnChain(organizerPrincipal, 100L, new RegisterOnChainRequest("0xnewtxhash1111111111111111111111111111111111111111111111111111111111")));
        assertTrue(ex.getMessage().contains("already registered on blockchain"));
    }

    @Test
    @DisplayName("23. Reject duplicate transaction hash across different events")
    void testRegisterEventOnChainDuplicateTxHashAcrossEventsRejected() {
        String txHash = "0x1111111111111111111111111111111111111111111111111111111111111111";
        testEvent.setBlockchainEventId(null);
        Event otherEvent = Event.builder().id(999L).blockchainEventId(txHash).build();

        when(eventRepository.findById(100L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizerUser));
        when(eventRepository.findByBlockchainEventId(txHash)).thenReturn(Optional.of(otherEvent));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> eventService.registerEventOnChain(organizerPrincipal, 100L, new RegisterOnChainRequest(txHash)));
        assertTrue(ex.getMessage().contains("already associated with another registered event"));
    }
}

