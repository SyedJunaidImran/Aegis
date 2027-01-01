package com.aegis.resale.service;

import com.aegis.blockchain.dto.ResaleListingRecord;
import com.aegis.blockchain.dto.ResalePurchaseRecord;
import com.aegis.blockchain.dto.ResaleReservationUpdateRecord;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.resale.dto.CancelResaleRequest;
import com.aegis.resale.dto.CreateResaleListingRequest;
import com.aegis.resale.dto.PurchaseResaleRequest;
import com.aegis.resale.dto.ResaleListingResponse;
import com.aegis.resale.entity.ResaleListing;
import com.aegis.resale.entity.ResaleStatus;
import com.aegis.resale.entity.WaitlistEntry;
import com.aegis.resale.entity.WaitlistStatus;
import com.aegis.resale.repository.ResaleListingRepository;
import com.aegis.resale.repository.WaitlistEntryRepository;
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

import java.math.BigInteger;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResaleServiceTest {

    @Mock
    private ResaleListingRepository resaleListingRepository;

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WaitlistEntryRepository waitlistEntryRepository;

    @Mock
    private BlockchainService blockchainService;

    @InjectMocks
    private ResaleService resaleService;

    private User seller;
    private User buyer;
    private User otherUser;
    private Event event;
    private Ticket ticket;
    private ResaleListing listing;

    private final String validTxHash = "0x1111111111111111111111111111111111111111111111111111111111111111";
    private final BigInteger faceValue = BigInteger.valueOf(50000000000000000L); // 0.05 ETH
    private final BigInteger askingPrice = BigInteger.valueOf(45000000000000000L); // 0.045 ETH

    @BeforeEach
    void setUp() {
        seller = User.builder()
                .id(1L)
                .email("seller@example.com")
                .fullName("Alice Seller")
                .role(Role.ROLE_USER)
                .walletAddress("0x1111111111111111111111111111111111111111")
                .build();

        buyer = User.builder()
                .id(2L)
                .email("buyer@example.com")
                .fullName("Bob Buyer")
                .role(Role.ROLE_USER)
                .walletAddress("0x2222222222222222222222222222222222222222")
                .build();

        otherUser = User.builder()
                .id(3L)
                .email("charlie@example.com")
                .fullName("Charlie Other")
                .role(Role.ROLE_USER)
                .walletAddress("0x3333333333333333333333333333333333333333")
                .build();

        event = Event.builder()
                .id(10L)
                .title("Tech Conference 2026")
                .venue("Convention Hall")
                .eventDate(Instant.now().plusSeconds(86400 * 30))
                .ticketPrice(faceValue)
                .maxTickets(100)
                .ticketsSold(100)
                .status(EventStatus.SOLD_OUT)
                .build();

        ticket = Ticket.builder()
                .id(50L)
                .tokenId(1001L)
                .event(event)
                .owner(seller)
                .status(TicketStatus.CONFIRMED)
                .pricePaid(faceValue)
                .transactionHash("0xaaaabbbbccccddddeeeeffff0000111122223333444455556666777788889999")
                .purchasedAt(Instant.now().minusSeconds(3600))
                .build();

        listing = ResaleListing.builder()
                .id(200L)
                .ticket(ticket)
                .seller(seller)
                .resalePrice(askingPrice)
                .status(ResaleStatus.ACTIVE)
                .listedAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("1. Successful resale listing updates ticket status and persists listing")
    void testCreateListingSuccess() {
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(askingPrice)
                .transactionHash(validTxHash)
                .build();

        when(ticketRepository.findById(50L)).thenReturn(Optional.of(ticket));
        when(resaleListingRepository.findByTicketId(50L)).thenReturn(Optional.empty());

        ResaleListingRecord record = ResaleListingRecord.builder()
                .tokenId(1001L)
                .price(askingPrice)
                .reservedBuyer(null)
                .reservedUntil(0L)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResaleListing(validTxHash, 1001L, askingPrice)).thenReturn(record);
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(invocation -> {
            ResaleListing l = invocation.getArgument(0);
            l.setId(201L);
            return l;
        });

        ResaleListingResponse response = resaleService.createListing(50L, request, seller.getId());

        assertNotNull(response);
        assertEquals(askingPrice, response.getResalePrice());
        assertEquals(TicketStatus.RESALE, ticket.getStatus());
        verify(ticketRepository).save(ticket);
        verify(resaleListingRepository).save(any(ResaleListing.class));
    }

    @Test
    @DisplayName("2. Non-owner cannot list a ticket")
    void testCreateListingNonOwnerRejected() {
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(askingPrice)
                .transactionHash(validTxHash)
                .build();

        when(ticketRepository.findById(50L)).thenReturn(Optional.of(ticket));

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> resaleService.createListing(50L, request, otherUser.getId()));
        assertTrue(ex.getMessage().contains("You do not own this ticket"));
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("3. Used ticket cannot be listed for resale")
    void testCreateListingUsedTicketRejected() {
        ticket.setStatus(TicketStatus.USED);
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(askingPrice)
                .transactionHash(validTxHash)
                .build();

        when(ticketRepository.findById(50L)).thenReturn(Optional.of(ticket));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.createListing(50L, request, seller.getId()));
        assertTrue(ex.getMessage().contains("Cannot resell an already used ticket"));
    }

    @Test
    @DisplayName("4. Resale price above face value is strictly rejected (Anti-Scalping)")
    void testCreateListingPriceAboveFaceValueRejected() {
        BigInteger scalpedPrice = faceValue.add(BigInteger.ONE); // 1 wei above face value
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(scalpedPrice)
                .transactionHash(validTxHash)
                .build();

        when(ticketRepository.findById(50L)).thenReturn(Optional.of(ticket));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.createListing(50L, request, seller.getId()));
        assertTrue(ex.getMessage().contains("Anti-scalping: resale price"));
        assertTrue(ex.getMessage().contains("cannot exceed original face value"));
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("5. Duplicate listing for already listed ticket is rejected")
    void testCreateListingDuplicateRejected() {
        ticket.setStatus(TicketStatus.RESALE);
        CreateResaleListingRequest request = CreateResaleListingRequest.builder()
                .resalePrice(askingPrice)
                .transactionHash(validTxHash)
                .build();

        when(ticketRepository.findById(50L)).thenReturn(Optional.of(ticket));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.createListing(50L, request, seller.getId()));
        assertTrue(ex.getMessage().contains("Ticket is already listed for resale"));
    }

    @Test
    @DisplayName("6. Successful resale purchase updates ownership, status, and waitlist entry")
    void testPurchaseListingSuccess() {
        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(ticketRepository.existsByTransactionHash(validTxHash)).thenReturn(false);

        ResalePurchaseRecord record = ResalePurchaseRecord.builder()
                .tokenId(1001L)
                .sellerWallet(seller.getWalletAddress())
                .buyerWallet(buyer.getWalletAddress())
                .pricePaid(askingPrice)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResalePurchase(validTxHash, 1001L, seller.getWalletAddress(), buyer.getWalletAddress(), askingPrice))
                .thenReturn(record);
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        WaitlistEntry waitlistEntry = WaitlistEntry.builder()
                .id(88L)
                .event(event)
                .user(buyer)
                .status(WaitlistStatus.WAITING)
                .position(1)
                .build();
        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyer.getId()))
                .thenReturn(Optional.of(waitlistEntry));

        ResaleListingResponse response = resaleService.purchaseListing(200L, request, buyer.getId());

        assertNotNull(response);
        assertEquals(ResaleStatus.SOLD, listing.getStatus());
        assertEquals(buyer, listing.getBuyer());
        assertEquals(buyer, ticket.getOwner());
        assertEquals(TicketStatus.CONFIRMED, ticket.getStatus());
        assertEquals(validTxHash, ticket.getTransactionHash());
        assertEquals(askingPrice, ticket.getPricePaid());
        assertEquals(WaitlistStatus.PURCHASED, waitlistEntry.getStatus());

        verify(ticketRepository).save(ticket);
        verify(resaleListingRepository).save(listing);
        verify(waitlistEntryRepository).save(waitlistEntry);
    }

    @Test
    @DisplayName("7. Buyer cannot purchase their own resale listing")
    void testPurchaseListingSellerCannotBeBuyer() {
        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.purchaseListing(200L, request, seller.getId()));
        assertTrue(ex.getMessage().contains("Seller cannot purchase own ticket"));
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("8. Failed or reverted blockchain transaction rejects resale purchase")
    void testPurchaseListingFailedBlockchainTxRejection() {
        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(ticketRepository.existsByTransactionHash(validTxHash)).thenReturn(false);

        when(blockchainService.verifyResalePurchase(validTxHash, 1001L, seller.getWalletAddress(), buyer.getWalletAddress(), askingPrice))
                .thenThrow(new BadRequestException("Blockchain transaction failed or was reverted"));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.purchaseListing(200L, request, buyer.getId()));
        assertTrue(ex.getMessage().contains("Blockchain transaction failed"));
        assertEquals(ResaleStatus.ACTIVE, listing.getStatus());
    }

    @Test
    @DisplayName("9. Duplicate transaction hash prevention")
    void testPurchaseListingDuplicateTransactionPrevention() {
        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(ticketRepository.existsByTransactionHash(validTxHash)).thenReturn(true);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.purchaseListing(200L, request, buyer.getId()));
        assertTrue(ex.getMessage().contains("Transaction hash has already been processed"));
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("10. Correct ticket ownership update after purchase")
    void testCorrectOwnershipUpdate() {
        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(ticketRepository.existsByTransactionHash(validTxHash)).thenReturn(false);

        ResalePurchaseRecord record = ResalePurchaseRecord.builder()
                .tokenId(1001L)
                .sellerWallet(seller.getWalletAddress())
                .buyerWallet(buyer.getWalletAddress())
                .pricePaid(askingPrice)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResalePurchase(validTxHash, 1001L, seller.getWalletAddress(), buyer.getWalletAddress(), askingPrice))
                .thenReturn(record);
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));
        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyer.getId())).thenReturn(Optional.empty());

        resaleService.purchaseListing(200L, request, buyer.getId());

        assertEquals(buyer.getId(), ticket.getOwner().getId());
        assertEquals(buyer.getEmail(), ticket.getOwner().getEmail());
    }

    @Test
    @DisplayName("14. Reservation is strictly restricted to the allocated waitlist buyer")
    void testReservationRestrictedToAllocatedBuyer() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().plusSeconds(3600)); // Future expiration

        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(otherUser.getId())).thenReturn(Optional.of(otherUser));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.purchaseListing(200L, request, otherUser.getId()));
        assertTrue(ex.getMessage().contains("temporarily reserved for waitlist buyer"));
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("15. Expired reservation allows any eligible buyer to purchase")
    void testExpiredReservationAllowsAnyBuyer() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().minusSeconds(10)); // Expired!

        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(userRepository.findById(otherUser.getId())).thenReturn(Optional.of(otherUser));
        when(ticketRepository.existsByTransactionHash(validTxHash)).thenReturn(false);
        when(blockchainService.clearResaleReservation(1001L)).thenReturn(
                ResaleReservationUpdateRecord.builder().tokenId(1001L).newReservedUntil(0L).build());

        ResalePurchaseRecord record = ResalePurchaseRecord.builder()
                .tokenId(1001L)
                .sellerWallet(seller.getWalletAddress())
                .buyerWallet(otherUser.getWalletAddress())
                .pricePaid(askingPrice)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.verifyResalePurchase(validTxHash, 1001L, seller.getWalletAddress(), otherUser.getWalletAddress(), askingPrice))
                .thenReturn(record);
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        ResaleListingResponse response = resaleService.purchaseListing(200L, request, otherUser.getId());
        assertNotNull(response);
        assertEquals(otherUser, ticket.getOwner());
    }

    @Test
    @DisplayName("Seller cancels resale listing successfully")
    void testCancelListingSuccess() {
        CancelResaleRequest request = CancelResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        when(blockchainService.verifyResaleListingCancellation(validTxHash, 1001L)).thenReturn(1001L);
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        ResaleListingResponse response = resaleService.cancelListing(200L, request, seller.getId());

        assertEquals(ResaleStatus.CANCELLED, response.getStatus());
        assertEquals(TicketStatus.CONFIRMED, ticket.getStatus());
        verify(ticketRepository).save(ticket);
    }

    @Test
    @DisplayName("Non-seller cannot cancel resale listing")
    void testCancelListingNonSellerRejected() {
        CancelResaleRequest request = CancelResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> resaleService.cancelListing(200L, request, otherUser.getId()));
        assertTrue(ex.getMessage().contains("Only the seller can cancel"));
    }

    @Test
    @DisplayName("FIFO reservation expiry and sequential next-buyer allocation (Buyer A -> Buyer B -> Buyer C -> Public ACTIVE)")
    void testFifoReservationExpiryAndNextBuyerAllocationChain() {
        // Buyer A (buyer, id=2), Buyer B (otherUser, id=3), Buyer C (buyerC, id=4)
        User buyerA = buyer;
        User buyerB = otherUser;
        User buyerC = User.builder()
                .id(4L)
                .email("david@example.com")
                .fullName("David Buyer C")
                .role(Role.ROLE_USER)
                .walletAddress("0x4444444444444444444444444444444444444444")
                .build();

        // 1. Initially, ticket is reserved for Buyer A, but reservation has expired
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyerA);
        listing.setReservedUntil(Instant.now().minusSeconds(100)); // expired

        WaitlistEntry entryA = WaitlistEntry.builder()
                .id(101L)
                .event(event)
                .user(buyerA)
                .position(1)
                .status(WaitlistStatus.OFFERED)
                .build();

        WaitlistEntry entryB = WaitlistEntry.builder()
                .id(102L)
                .event(event)
                .user(buyerB)
                .position(2)
                .status(WaitlistStatus.WAITING)
                .build();

        WaitlistEntry entryC = WaitlistEntry.builder()
                .id(103L)
                .event(event)
                .user(buyerC)
                .position(3)
                .status(WaitlistStatus.WAITING)
                .build();

        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        when(blockchainService.reassignResaleReservation(eq(1001L), eq(buyerB.getWalletAddress()), anyLong())).thenReturn(
                ResaleReservationUpdateRecord.builder()
                        .tokenId(1001L)
                        .newBuyer(buyerB.getWalletAddress())
                        .newReservedUntil(Instant.now().plusSeconds(86400).getEpochSecond())
                        .transactionHash("0x1111222233334444555566667777888899990000aaaabbbbccccddddeeeeffff")
                        .build()
        );
        when(blockchainService.reassignResaleReservation(eq(1001L), eq(buyerC.getWalletAddress()), anyLong())).thenReturn(
                ResaleReservationUpdateRecord.builder()
                        .tokenId(1001L)
                        .newBuyer(buyerC.getWalletAddress())
                        .newReservedUntil(Instant.now().plusSeconds(86400).getEpochSecond())
                        .transactionHash("0x2222333344445555666677778888999900001111aaaabbbbccccddddeeeeffff")
                        .build()
        );
        when(blockchainService.clearResaleReservation(1001L)).thenReturn(
                ResaleReservationUpdateRecord.builder()
                        .tokenId(1001L)
                        .newBuyer(null)
                        .newReservedUntil(0L)
                        .transactionHash("0x3333444455556666777788889999000011112222aaaabbbbccccddddeeeeffff")
                        .build()
        );

        // When checking Buyer A:
        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyerA.getId()))
                .thenReturn(Optional.of(entryA));
        // Next waiting is Buyer B
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.of(entryB));

        // Trigger allocation check for Buyer A expiry
        ResaleListing updatedListingB = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        // Verify Buyer A was marked EXPIRED
        assertEquals(WaitlistStatus.EXPIRED, entryA.getStatus());
        verify(waitlistEntryRepository).save(entryA);

        // Verify Buyer B is allocated OFFERED with new 24h reservation
        assertEquals(WaitlistStatus.OFFERED, entryB.getStatus());
        assertNotNull(entryB.getExpiresAt());
        verify(waitlistEntryRepository).save(entryB);

        assertEquals(ResaleStatus.RESERVED, updatedListingB.getStatus());
        assertEquals(buyerB, updatedListingB.getReservedBuyer());
        assertNotNull(updatedListingB.getReservedUntil());
        assertTrue(updatedListingB.getOnChainReservationConfirmed()); // Confirmed on-chain by relayer

        // 2. Now simulate Buyer B's reservation window also expires without purchase
        updatedListingB.setReservedUntil(Instant.now().minusSeconds(50));
        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyerB.getId()))
                .thenReturn(Optional.of(entryB));
        // Next waiting is now Buyer C
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.of(entryC));

        ResaleListing updatedListingC = resaleService.checkAndAllocateNextWaitlistBuyer(updatedListingB);

        // Verify Buyer B was marked EXPIRED
        assertEquals(WaitlistStatus.EXPIRED, entryB.getStatus());
        verify(waitlistEntryRepository, times(2)).save(entryB);

        // Verify Buyer C is allocated OFFERED with new reservation
        assertEquals(WaitlistStatus.OFFERED, entryC.getStatus());
        assertNotNull(entryC.getExpiresAt());
        verify(waitlistEntryRepository).save(entryC);

        assertEquals(ResaleStatus.RESERVED, updatedListingC.getStatus());
        assertEquals(buyerC, updatedListingC.getReservedBuyer());
        assertTrue(updatedListingC.getOnChainReservationConfirmed());

        // 3. Now simulate Buyer C's reservation window also expires and no more waiting buyers remain
        updatedListingC.setReservedUntil(Instant.now().minusSeconds(10));
        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyerC.getId()))
                .thenReturn(Optional.of(entryC));
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.empty());

        ResaleListing publicListing = resaleService.checkAndAllocateNextWaitlistBuyer(updatedListingC);

        // Verify Buyer C was marked EXPIRED
        assertEquals(WaitlistStatus.EXPIRED, entryC.getStatus());
        verify(waitlistEntryRepository, times(2)).save(entryC);

        // Verify listing transitions to open public ACTIVE listing after confirmed on-chain clear
        assertEquals(ResaleStatus.ACTIVE, publicListing.getStatus());
        assertNull(publicListing.getReservedBuyer());
        assertNull(publicListing.getReservedUntil());
        assertTrue(publicListing.getOnChainReservationConfirmed());
    }

    @Test
    @DisplayName("Failed relayer transaction does not confirm reassignment and keeps listing locked")
    void testFailedRelayerTransactionDoesNotConfirmReassignment() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().minusSeconds(100)); // expired

        WaitlistEntry entryA = WaitlistEntry.builder()
                .id(101L)
                .event(event)
                .user(buyer)
                .status(WaitlistStatus.OFFERED)
                .build();
        WaitlistEntry entryB = WaitlistEntry.builder()
                .id(102L)
                .event(event)
                .user(otherUser)
                .status(WaitlistStatus.WAITING)
                .build();

        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyer.getId())).thenReturn(Optional.of(entryA));
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.of(entryB));
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        // Relayer fails
        when(blockchainService.reassignResaleReservation(anyLong(), anyString(), anyLong()))
                .thenThrow(new BadRequestException("Relayer gas estimation failed"));

        ResaleListing result = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        // Status remains RESERVED and onChainReservationConfirmed is false
        assertEquals(ResaleStatus.RESERVED, result.getStatus());
        assertFalse(result.getOnChainReservationConfirmed());
        // Entry B must not be OFFERED since on-chain tx failed
        assertNotEquals(WaitlistStatus.OFFERED, entryB.getStatus());
    }

    @Test
    @DisplayName("Failed reservation clearing does not expose public purchase")
    void testFailedReservationClearingDoesNotExposePublicPurchase() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().minusSeconds(100)); // expired

        WaitlistEntry entryA = WaitlistEntry.builder()
                .id(101L)
                .event(event)
                .user(buyer)
                .status(WaitlistStatus.OFFERED)
                .build();

        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyer.getId())).thenReturn(Optional.of(entryA));
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.empty()); // No waiting buyers
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        // Relayer clearing fails
        when(blockchainService.clearResaleReservation(1001L))
                .thenThrow(new BadRequestException("Relayer clearing transaction reverted"));

        ResaleListing result = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        // Crucial: Must NOT become ACTIVE! Must remain locked in RESERVED
        assertNotEquals(ResaleStatus.ACTIVE, result.getStatus());
        assertEquals(ResaleStatus.RESERVED, result.getStatus());
        assertFalse(result.getOnChainReservationConfirmed());
    }

    @Test
    @DisplayName("Duplicate expiry processing does not reassign active unexpired reservation")
    void testDuplicateExpiryProcessingDoesNotAllocateMultipleBuyers() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().plusSeconds(3600)); // Active in the future

        ResaleListing result = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        assertSame(listing, result);
        verifyNoInteractions(blockchainService);
    }

    @Test
    @DisplayName("Purchase attempt on expired reservation awaiting reassignment is rejected")
    void testPurchaseOnExpiredReservationAwaitingReassignmentRejected() {
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().minusSeconds(50)); // Expired

        PurchaseResaleRequest request = PurchaseResaleRequest.builder()
                .transactionHash(validTxHash)
                .build();

        when(resaleListingRepository.findByIdWithLock(200L)).thenReturn(Optional.of(listing));
        // checkAndAllocateNextWaitlistBuyer fails to reassign
        when(userRepository.findById(otherUser.getId())).thenReturn(Optional.of(otherUser));
        when(blockchainService.clearResaleReservation(1001L))
                .thenThrow(new BadRequestException("RPC timeout"));
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> resaleService.purchaseListing(200L, request, otherUser.getId()));
        assertTrue(ex.getMessage().contains("awaiting on-chain reassignment or clearing"));
    }

    @Test
    @DisplayName("Clock skew: early reassignment when EVM timestamp lags backend is safely retained in RESERVED, and retry succeeds after expiry")
    void testClockSkewEarlyReassignmentSafelyRetainedInReservedAndRetrySucceeds() {
        // Setup: listing is reserved for buyer A, backend time has reached expiration timestamp
        listing.setStatus(ResaleStatus.RESERVED);
        listing.setReservedBuyer(buyer);
        listing.setReservedUntil(Instant.now().minusSeconds(3)); // Backend clock is slightly ahead

        WaitlistEntry entryA = WaitlistEntry.builder()
                .id(101L)
                .event(event)
                .user(buyer)
                .status(WaitlistStatus.OFFERED)
                .build();
        WaitlistEntry entryB = WaitlistEntry.builder()
                .id(102L)
                .event(event)
                .user(otherUser)
                .status(WaitlistStatus.WAITING)
                .position(2)
                .build();

        when(waitlistEntryRepository.findByEventIdAndUserId(event.getId(), buyer.getId())).thenReturn(Optional.of(entryA));
        when(waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(event.getId(), WaitlistStatus.WAITING))
                .thenReturn(Optional.of(entryB));
        when(resaleListingRepository.save(any(ResaleListing.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Simulate clock skew: Smart contract node's block.timestamp < ticket.reservedUntil
        // Smart contract reverts: "Previous reservation has not expired"
        when(blockchainService.reassignResaleReservation(eq(1001L), eq(otherUser.getWalletAddress()), anyLong()))
                .thenThrow(new BadRequestException("execution reverted: Previous reservation has not expired"));

        ResaleListing earlyResult = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        // Verification 1: Listing remains RESERVED, unconfirmed on-chain, not exposed to public ACTIVE
        assertEquals(ResaleStatus.RESERVED, earlyResult.getStatus());
        assertFalse(earlyResult.getOnChainReservationConfirmed());
        assertNotEquals(WaitlistStatus.OFFERED, entryB.getStatus());
        assertEquals(buyer, earlyResult.getReservedBuyer());

        // 2. Simulate retry after EVM block timestamp advances past expiry
        long newExpiryEpoch = Instant.now().plusSeconds(86400).getEpochSecond();
        ResaleReservationUpdateRecord updateRecord = ResaleReservationUpdateRecord.builder()
                .tokenId(1001L)
                .newBuyer(otherUser.getWalletAddress())
                .newReservedUntil(newExpiryEpoch)
                .transactionHash(validTxHash)
                .build();
        when(blockchainService.reassignResaleReservation(eq(1001L), eq(otherUser.getWalletAddress()), anyLong()))
                .thenReturn(updateRecord);

        ResaleListing retryResult = resaleService.checkAndAllocateNextWaitlistBuyer(listing);

        // Verification 2: Retry succeeds, listing is RESERVED for Buyer B, on-chain confirmed
        assertEquals(ResaleStatus.RESERVED, retryResult.getStatus());
        assertEquals(otherUser, retryResult.getReservedBuyer());
        assertTrue(retryResult.getOnChainReservationConfirmed());
        assertEquals(Instant.ofEpochSecond(newExpiryEpoch), retryResult.getReservedUntil());
        assertEquals(WaitlistStatus.EXPIRED, entryA.getStatus());
        assertEquals(WaitlistStatus.OFFERED, entryB.getStatus());
        assertEquals(Instant.ofEpochSecond(newExpiryEpoch), entryB.getExpiresAt());
        verify(waitlistEntryRepository).save(entryA);
        verify(waitlistEntryRepository).save(entryB);
    }
}
