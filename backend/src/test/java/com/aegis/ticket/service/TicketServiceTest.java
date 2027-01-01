package com.aegis.ticket.service;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.blockchain.dto.PurchaseTicketRequest;
import com.aegis.blockchain.dto.TicketMintRecord;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.ticket.dto.TicketResponse;
import com.aegis.ticket.entity.Ticket;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BlockchainService blockchainService;

    @InjectMocks
    private TicketService ticketService;

    private User buyer;
    private User organizer;
    private User admin;
    private User otherUser;

    private UserPrincipal buyerPrincipal;
    private UserPrincipal organizerPrincipal;
    private UserPrincipal adminPrincipal;
    private UserPrincipal otherPrincipal;

    private Event event;
    private final String txHash = "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private final String buyerWallet = "0x3333333333333333333333333333333333333333";
    private final BigInteger ticketPrice = new BigInteger("50000000000000000"); // 0.05 ETH

    @BeforeEach
    void setUp() {
        organizer = User.builder()
                .id(1L)
                .email("organizer@aegis.com")
                .fullName("Organizer Olivia")
                .role(Role.ROLE_ORGANIZER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();
        organizerPrincipal = UserPrincipal.create(organizer);

        buyer = User.builder()
                .id(2L)
                .email("buyer@aegis.com")
                .fullName("Buyer Bob")
                .role(Role.ROLE_USER)
                .walletAddress(buyerWallet)
                .build();
        buyerPrincipal = UserPrincipal.create(buyer);

        admin = User.builder()
                .id(3L)
                .email("admin@aegis.com")
                .fullName("Admin Adam")
                .role(Role.ROLE_ADMIN)
                .build();
        adminPrincipal = UserPrincipal.create(admin);

        otherUser = User.builder()
                .id(4L)
                .email("other@aegis.com")
                .fullName("Other Otis")
                .role(Role.ROLE_USER)
                .walletAddress("0x4444444444444444444444444444444444444444")
                .build();
        otherPrincipal = UserPrincipal.create(otherUser);

        event = Event.builder()
                .id(100L)
                .organizer(organizer)
                .title("Web3 World Congress")
                .venue("Convention Center")
                .eventDate(Instant.now().plus(30, ChronoUnit.DAYS))
                .ticketPrice(ticketPrice)
                .maxTickets(10)
                .ticketsSold(0)
                .status(EventStatus.ACTIVE)
                .build();
    }

    @Test
    @DisplayName("1. Successful ticket purchase flow after on-chain mint verification")
    void testPurchaseTicketSuccess() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByTransactionHash(txHash)).thenReturn(false);

        TicketMintRecord mintRecord = TicketMintRecord.builder()
                .tokenId(101L)
                .eventId(100L)
                .buyerWallet(buyerWallet)
                .pricePaid(ticketPrice)
                .transactionHash(txHash)
                .build();

        when(blockchainService.verifyTicketMint(eq(txHash), eq(100L), eq(buyerWallet), eq(ticketPrice)))
                .thenReturn(mintRecord);
        when(ticketRepository.existsByTokenId(101L)).thenReturn(false);

        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            t.setId(500L);
            return t;
        });

        PurchaseTicketRequest request = new PurchaseTicketRequest(txHash);
        TicketResponse response = ticketService.purchaseTicket(buyerPrincipal, 100L, request);

        assertNotNull(response);
        assertEquals(500L, response.getId());
        assertEquals(101L, response.getTokenId());
        assertEquals(TicketStatus.CONFIRMED, response.getStatus());
        assertEquals(ticketPrice, response.getPricePaid());
        assertEquals(txHash, response.getTransactionHash());
        assertEquals(1, event.getTicketsSold());
        verify(eventRepository, times(1)).save(event);
    }

    @Test
    @DisplayName("2. Event status transitions to SOLD_OUT when capacity reached")
    void testPurchaseTicketTransitionsToSoldOut() {
        event.setMaxTickets(1);
        event.setTicketsSold(0);

        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByTransactionHash(txHash)).thenReturn(false);

        TicketMintRecord mintRecord = TicketMintRecord.builder()
                .tokenId(1L)
                .eventId(100L)
                .buyerWallet(buyerWallet)
                .pricePaid(ticketPrice)
                .transactionHash(txHash)
                .build();

        when(blockchainService.verifyTicketMint(any(), any(), any(), any())).thenReturn(mintRecord);
        when(ticketRepository.existsByTokenId(1L)).thenReturn(false);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

        ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash));

        assertEquals(1, event.getTicketsSold());
        assertEquals(EventStatus.SOLD_OUT, event.getStatus());
    }

    @Test
    @DisplayName("3. Reject purchase when user has no linked wallet")
    void testRejectPurchaseWithoutLinkedWallet() {
        buyer.setWalletAddress(null);
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("must link a verified Ethereum wallet"));
    }

    @Test
    @DisplayName("4. Reject purchase when event is not active")
    void testRejectPurchaseWhenEventNotActive() {
        event.setStatus(EventStatus.CANCELLED);
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("Event is not currently active"));
    }

    @Test
    @DisplayName("5. Reject purchase when event date has passed")
    void testRejectPurchaseWhenEventDatePassed() {
        event.setEventDate(Instant.now().minus(2, ChronoUnit.HOURS));
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("already occurred"));
    }

    @Test
    @DisplayName("6. Reject purchase when event is sold out")
    void testRejectPurchaseWhenEventSoldOut() {
        event.setTicketsSold(10);
        event.setMaxTickets(10);
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("completely sold out"));
    }

    @Test
    @DisplayName("7. Duplicate transaction processing prevention")
    void testRejectDuplicateTransactionHash() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByTransactionHash(txHash)).thenReturn(true);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("Transaction hash has already been processed"));
    }

    @Test
    @DisplayName("8. Duplicate token ID rejection")
    void testRejectDuplicateTokenId() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(buyer));
        when(eventRepository.findById(100L)).thenReturn(Optional.of(event));
        when(ticketRepository.existsByTransactionHash(txHash)).thenReturn(false);

        TicketMintRecord mintRecord = TicketMintRecord.builder()
                .tokenId(99L)
                .eventId(100L)
                .buyerWallet(buyerWallet)
                .pricePaid(ticketPrice)
                .build();
        when(blockchainService.verifyTicketMint(any(), any(), any(), any())).thenReturn(mintRecord);
        when(ticketRepository.existsByTokenId(99L)).thenReturn(true); // Already exists

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> ticketService.purchaseTicket(buyerPrincipal, 100L, new PurchaseTicketRequest(txHash)));
        assertTrue(ex.getMessage().contains("already been issued"));
    }

    @Test
    @DisplayName("9. Get my tickets returns user's purchased tickets")
    void testGetMyTickets() {
        Ticket ticket = Ticket.builder()
                .id(1L)
                .tokenId(10L)
                .event(event)
                .owner(buyer)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(ticketPrice)
                .purchasedAt(Instant.now())
                .build();

        Page<Ticket> page = new PageImpl<>(List.of(ticket));
        when(ticketRepository.findByOwnerId(eq(2L), any())).thenReturn(page);

        Page<TicketResponse> result = ticketService.getMyTickets(buyerPrincipal, PageRequest.of(0, 10));

        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals(10L, result.getContent().get(0).getTokenId());
    }

    @Test
    @DisplayName("10. Ticket access by owner succeeds")
    void testGetTicketByIdOwnerAccess() {
        Ticket ticket = Ticket.builder()
                .id(1L)
                .tokenId(10L)
                .event(event)
                .owner(buyer)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(ticketPrice)
                .build();
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));

        TicketResponse response = ticketService.getTicketById(buyerPrincipal, 1L);
        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("11. Ticket access by unauthorized third party is forbidden (403)")
    void testGetTicketByIdForbiddenForOtherUser() {
        Ticket ticket = Ticket.builder()
                .id(1L)
                .tokenId(10L)
                .event(event)
                .owner(buyer)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(ticketPrice)
                .build();
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> ticketService.getTicketById(otherPrincipal, 1L));
        assertTrue(ex.getMessage().contains("do not have permission"));
    }
}

