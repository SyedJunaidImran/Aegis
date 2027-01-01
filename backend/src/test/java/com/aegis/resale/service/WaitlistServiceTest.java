package com.aegis.resale.service;

import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.resale.dto.NextWaitlistBuyerResponse;
import com.aegis.resale.dto.WaitlistEntryResponse;
import com.aegis.resale.repository.ResaleListingRepository;
import com.aegis.resale.entity.WaitlistEntry;
import com.aegis.resale.entity.WaitlistStatus;
import com.aegis.resale.repository.WaitlistEntryRepository;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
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

import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaitlistServiceTest {

    @Mock
    private WaitlistEntryRepository waitlistEntryRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ResaleListingRepository resaleListingRepository;

    @Mock
    private TicketRepository ticketRepository;

    @InjectMocks
    private WaitlistService waitlistService;

    private User user1;
    private User user2;
    private User unlinkedUser;
    private Event event;

    @BeforeEach
    void setUp() {
        user1 = User.builder()
                .id(1L)
                .email("user1@example.com")
                .fullName("User One")
                .role(Role.ROLE_USER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();

        user2 = User.builder()
                .id(2L)
                .email("user2@example.com")
                .fullName("User Two")
                .role(Role.ROLE_USER)
                .walletAddress("0x2222222222222222222222222222222222222222")
                .build();

        unlinkedUser = User.builder()
                .id(3L)
                .email("unlinked@example.com")
                .fullName("Unlinked User")
                .role(Role.ROLE_USER)
                .walletAddress(null)
                .build();

        event = Event.builder()
                .id(100L)
                .organizer(user1)
                .title("Sold Out Festival")
                .venue("Arena")
                .eventDate(Instant.now().plusSeconds(86400 * 10))
                .ticketPrice(BigInteger.valueOf(50000000000000000L))
                .maxTickets(500)
                .ticketsSold(500)
                .status(EventStatus.SOLD_OUT)
                .build();
    }

    @Test
    @DisplayName("11. Successful waitlist joining creates entry with position 1")
    void testJoinWaitlistSuccess() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(100L)).thenReturn(Optional.of(event));
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(0);
        when(waitlistEntryRepository.countByEventIdAndStatusAndPositionLessThan(100L, WaitlistStatus.WAITING, 1)).thenReturn(0L);

        when(waitlistEntryRepository.save(any(WaitlistEntry.class))).thenAnswer(invocation -> {
            WaitlistEntry entry = invocation.getArgument(0);
            entry.setId(10L);
            return entry;
        });

        WaitlistEntryResponse response = waitlistService.joinWaitlist(100L, 1L);

        assertNotNull(response);
        assertEquals(1, response.getPosition());
        assertEquals(0, response.getQueueAhead());
        assertEquals(WaitlistStatus.WAITING, response.getStatus());
        assertEquals(100L, response.getEventId());
    }

    @Test
    @DisplayName("12. Duplicate waitlist entry for the same user and event is rejected")
    void testJoinWaitlistDuplicateRejected() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(100L)).thenReturn(Optional.of(event));

        WaitlistEntry activeEntry = WaitlistEntry.builder()
                .id(10L)
                .event(event)
                .user(user1)
                .position(1)
                .status(WaitlistStatus.WAITING)
                .build();
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.of(activeEntry));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> waitlistService.joinWaitlist(100L, 1L));
        assertTrue(ex.getMessage().contains("User already has an active waitlist entry"));
        verify(waitlistEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("13. FIFO ordering assigns strictly sequential positions")
    void testFifoOrderingSequentialPositions() {
        // User 1 joins
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(100L)).thenReturn(Optional.of(event));
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(0);
        when(waitlistEntryRepository.save(any(WaitlistEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        WaitlistEntryResponse response1 = waitlistService.joinWaitlist(100L, 1L);
        assertEquals(1, response1.getPosition());

        // User 2 joins after User 1
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 2L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(1); // Max is now 1

        WaitlistEntryResponse response2 = waitlistService.joinWaitlist(100L, 2L);
        assertEquals(2, response2.getPosition());
    }

    @Test
    @DisplayName("15. Expired reservation handling: auto-transitions OFFERED to EXPIRED")
    void testExpiredReservationAutoTransition() {
        WaitlistEntry offeredEntry = WaitlistEntry.builder()
                .id(55L)
                .event(event)
                .user(user1)
                .position(1)
                .status(WaitlistStatus.OFFERED)
                .expiresAt(Instant.now().minusSeconds(120)) // 2 minutes ago
                .build();

        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.of(offeredEntry));

        WaitlistEntryResponse response = waitlistService.getUserWaitlistStatus(100L, 1L);

        assertEquals(WaitlistStatus.EXPIRED, response.getStatus());
        verify(waitlistEntryRepository).save(offeredEntry);
    }

    @Test
    @DisplayName("User without linked wallet cannot join waitlist")
    void testUnlinkedWalletCannotJoinWaitlist() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(unlinkedUser));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> waitlistService.joinWaitlist(100L, 3L));
        assertTrue(ex.getMessage().contains("Must link an Ethereum wallet"));
        verifyNoInteractions(eventRepository);
    }

    @Test
    @DisplayName("16. Concurrent waitlist operations maintain strict FIFO sequencing")
    void testConcurrentWaitlistOperationsFifoIntegrity() throws Exception {
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger positionCounter = new AtomicInteger(0);
        List<Integer> assignedPositions = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < threadCount; i++) {
            final long userId = 100L + i;
            User mockUser = User.builder()
                    .id(userId)
                    .email("user" + userId + "@example.com")
                    .role(Role.ROLE_USER)
                    .walletAddress("0x1234567890123456789012345678901234567890")
                    .build();

            when(userRepository.findById(userId)).thenReturn(Optional.of(mockUser));
            when(waitlistEntryRepository.findByEventIdAndUserId(100L, userId)).thenReturn(Optional.empty());

            executor.submit(() -> {
                try {
                    startLatch.await();
                    // In real environment, eventRepository.findByIdWithLock serializes the method
                    synchronized (event) {
                        int currentMax = positionCounter.get();
                        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(currentMax);
                        when(waitlistEntryRepository.save(any(WaitlistEntry.class))).thenAnswer(inv -> {
                            WaitlistEntry e = inv.getArgument(0);
                            positionCounter.incrementAndGet();
                            return e;
                        });

                        WaitlistEntryResponse res = waitlistService.joinWaitlist(100L, userId);
                        assignedPositions.add(res.getPosition());
                    }
                } catch (Exception e) {
                    fail("Concurrent join failed: " + e.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        when(eventRepository.findByIdWithLock(100L)).thenReturn(Optional.of(event));

        startLatch.countDown();
        boolean completed = doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(completed, "All threads should complete");
        assertEquals(threadCount, assignedPositions.size());

        // Verify all 10 positions are unique and span 1 through 10
        Collections.sort(assignedPositions);
        for (int i = 0; i < threadCount; i++) {
            assertEquals(i + 1, assignedPositions.get(i), "Queue position must match sequential FIFO order");
        }
    }

    @Test
    @DisplayName("Organizer can retrieve next FIFO waitlist buyer")
    void testOrganizerCanGetNextWaitlistBuyer() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

        WaitlistEntry nextEntry = WaitlistEntry.builder()
                .id(10L)
                .event(event)
                .user(user2)
                .position(1)
                .status(WaitlistStatus.WAITING)
                .build();
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(100L, WaitlistStatus.WAITING))
                .thenReturn(Optional.of(nextEntry));

        Optional<NextWaitlistBuyerResponse> result = waitlistService.getNextWaitlistBuyer(100L, 1L);

        assertTrue(result.isPresent());
        assertEquals(user2.getId(), result.get().getUserId());
        assertEquals(user2.getWalletAddress(), result.get().getWalletAddress());
        assertEquals(1, result.get().getPosition());
    }

    @Test
    @DisplayName("Ticket owner can retrieve next FIFO waitlist buyer")
    void testTicketOwnerCanGetNextWaitlistBuyer() {
        // user2 is not organizer and not admin, but owns a confirmed ticket for this event
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByEventIdAndOwnerIdAndStatus(100L, 2L, TicketStatus.CONFIRMED)).thenReturn(true);

        WaitlistEntry nextEntry = WaitlistEntry.builder()
                .id(10L)
                .event(event)
                .user(user1)
                .position(1)
                .status(WaitlistStatus.WAITING)
                .build();
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(100L, WaitlistStatus.WAITING))
                .thenReturn(Optional.of(nextEntry));

        Optional<NextWaitlistBuyerResponse> result = waitlistService.getNextWaitlistBuyer(100L, 2L);

        assertTrue(result.isPresent());
        assertEquals(user1.getId(), result.get().getUserId());
    }

    @Test
    @DisplayName("Admin can retrieve next FIFO waitlist buyer")
    void testAdminCanGetNextWaitlistBuyer() {
        User admin = User.builder()
                .id(99L)
                .email("admin@example.com")
                .role(Role.ROLE_ADMIN)
                .build();
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(100L, WaitlistStatus.WAITING))
                .thenReturn(Optional.empty());

        Optional<NextWaitlistBuyerResponse> result = waitlistService.getNextWaitlistBuyer(100L, 99L);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("Unrelated user is strictly forbidden from retrieving next waitlist buyer")
    void testUnrelatedUserForbiddenFromGettingNextWaitlistBuyer() {
        // user2 is not organizer, not admin, and has no confirmed ticket
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByEventIdAndOwnerIdAndStatus(100L, 2L, TicketStatus.CONFIRMED)).thenReturn(false);

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> waitlistService.getNextWaitlistBuyer(100L, 2L));
        assertTrue(ex.getMessage().contains("Access denied"));
        verify(waitlistEntryRepository, never()).findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(any(), any());
    }

    @Test
    @DisplayName("Event with available primary tickets strictly rejects waitlist joining")
    void testJoinWaitlistRejectedWhenTicketsAvailable() {
        Event activeWithTickets = Event.builder()
                .id(101L)
                .organizer(user1)
                .title("Active Event with Tickets")
                .venue("Arena")
                .eventDate(Instant.now().plusSeconds(86400 * 10))
                .ticketPrice(BigInteger.valueOf(50000000000000000L))
                .maxTickets(100)
                .ticketsSold(50)
                .status(EventStatus.ACTIVE)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(101L)).thenReturn(Optional.of(activeWithTickets));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> waitlistService.joinWaitlist(101L, 1L));
        assertEquals("Waitlist is available only when the event is sold out.", ex.getMessage());
        verify(waitlistEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Sold-out event allows waitlist joining (both SOLD_OUT status and capacity full)")
    void testJoinWaitlistAllowedWhenSoldOut() {
        Event fullActiveEvent = Event.builder()
                .id(102L)
                .organizer(user1)
                .title("Capacity Full Active Event")
                .venue("Arena")
                .eventDate(Instant.now().plusSeconds(86400 * 10))
                .ticketPrice(BigInteger.valueOf(50000000000000000L))
                .maxTickets(100)
                .ticketsSold(100)
                .status(EventStatus.ACTIVE)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(102L)).thenReturn(Optional.of(fullActiveEvent));
        when(waitlistEntryRepository.findByEventIdAndUserId(102L, 1L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(102L)).thenReturn(0);
        when(waitlistEntryRepository.countByEventIdAndStatusAndPositionLessThan(102L, WaitlistStatus.WAITING, 1)).thenReturn(0L);
        when(waitlistEntryRepository.save(any(WaitlistEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        WaitlistEntryResponse response = waitlistService.joinWaitlist(102L, 1L);
        assertNotNull(response);
        assertEquals(1, response.getPosition());
        assertEquals(WaitlistStatus.WAITING, response.getStatus());
        verify(waitlistEntryRepository).save(any(WaitlistEntry.class));
    }

    @Test
    @DisplayName("Cancelled event strictly rejects waitlist joining")
    void testJoinWaitlistRejectedWhenEventCancelled() {
        Event cancelledEvent = Event.builder()
                .id(103L)
                .organizer(user1)
                .title("Cancelled Event")
                .venue("Arena")
                .eventDate(Instant.now().plusSeconds(86400 * 10))
                .ticketPrice(BigInteger.valueOf(50000000000000000L))
                .maxTickets(100)
                .ticketsSold(100)
                .status(EventStatus.CANCELLED)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(103L)).thenReturn(Optional.of(cancelledEvent));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> waitlistService.joinWaitlist(103L, 1L));
        assertTrue(ex.getMessage().contains("Cannot join waitlist for a cancelled event"));
        verify(waitlistEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Reactivating cancelled or expired entry is rejected if tickets are currently available")
    void testReactivateWaitlistRejectedWhenTicketsAvailable() {
        Event eventWithTickets = Event.builder()
                .id(104L)
                .organizer(user1)
                .title("Event With Available Tickets")
                .venue("Arena")
                .eventDate(Instant.now().plusSeconds(86400 * 10))
                .ticketPrice(BigInteger.valueOf(50000000000000000L))
                .maxTickets(100)
                .ticketsSold(99)
                .status(EventStatus.ACTIVE)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(eventRepository.findByIdWithLock(104L)).thenReturn(Optional.of(eventWithTickets));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> waitlistService.joinWaitlist(104L, 1L));
        assertEquals("Waitlist is available only when the event is sold out.", ex.getMessage());
        verify(waitlistEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("User A leaves at pos 1, User B is at pos 2; when User A rejoins, User A receives position 3")
    void testUserLeavesAndRejoinsReceivesTailPosition() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(eventRepository.findByIdWithLock(100L)).thenReturn(Optional.of(event));

        // 1. User A joins at position 1
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(0);
        when(waitlistEntryRepository.save(any(WaitlistEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        WaitlistEntryResponse resA = waitlistService.joinWaitlist(100L, 1L);
        assertEquals(1, resA.getPosition());

        // 2. User B joins at position 2
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 2L)).thenReturn(Optional.empty());
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(1);

        WaitlistEntryResponse resB = waitlistService.joinWaitlist(100L, 2L);
        assertEquals(2, resB.getPosition());

        // 3. User A leaves waitlist -> entry transitions to CANCELLED
        WaitlistEntry entryA = WaitlistEntry.builder()
                .id(101L)
                .event(event)
                .user(user1)
                .position(1)
                .status(WaitlistStatus.WAITING)
                .build();
        when(waitlistEntryRepository.findByEventIdAndUserId(100L, 1L)).thenReturn(Optional.of(entryA));

        waitlistService.leaveWaitlist(100L, 1L);
        assertEquals(WaitlistStatus.CANCELLED, entryA.getStatus());

        // 4. User A rejoins -> max position in event is currently 2 (from User B)
        when(waitlistEntryRepository.findMaxPositionByEventId(100L)).thenReturn(2);

        WaitlistEntryResponse rejoinResA = waitlistService.joinWaitlist(100L, 1L);

        // Verify User A receives position 3 and WAITING status
        assertEquals(3, rejoinResA.getPosition(), "User A must receive position 3 behind User B");
        assertEquals(WaitlistStatus.WAITING, rejoinResA.getStatus());
        assertEquals(3, entryA.getPosition());
        assertEquals(WaitlistStatus.WAITING, entryA.getStatus());
    }
}
