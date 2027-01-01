package com.aegis.resale.service;

import com.aegis.blockchain.dto.ResaleListingRecord;
import com.aegis.blockchain.dto.ResalePurchaseRecord;
import com.aegis.blockchain.dto.ResaleReservationUpdateRecord;
import com.aegis.blockchain.service.BlockchainService;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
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
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Service managing the official secondary ticket resale marketplace.
 * Enforces strict anti-scalping original face-value caps, loop-free FIFO waitlist
 * priority reservation windows, and on-chain verified state transitions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResaleService {

    private final ResaleListingRepository resaleListingRepository;
    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final WaitlistEntryRepository waitlistEntryRepository;
    private final BlockchainService blockchainService;

    /**
     * Lists a confirmed ticket on the official secondary marketplace.
     */
    @Transactional
    public ResaleListingResponse createListing(Long ticketId, CreateResaleListingRequest request, Long userId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found: " + ticketId));

        // 1. Authorization: Only the current ticket owner can list
        if (!ticket.getOwner().getId().equals(userId)) {
            throw new ForbiddenException("You do not own this ticket");
        }

        // 2. Seller must have a linked Ethereum wallet
        if (ticket.getOwner().getWalletAddress() == null || ticket.getOwner().getWalletAddress().isBlank()) {
            throw new BadRequestException("Must link an Ethereum wallet before listing tickets for resale");
        }

        // 3. Ticket eligibility checks
        if (ticket.getStatus() == TicketStatus.USED) {
            throw new BadRequestException("Cannot resell an already used ticket");
        }
        if (ticket.getStatus() == TicketStatus.RESALE) {
            throw new BadRequestException("Ticket is already listed for resale");
        }
        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            throw new BadRequestException("Ticket is not eligible for resale (current status: " + ticket.getStatus() + ")");
        }

        // 4. Mandatory Anti-Scalping Rule: Resale price <= Original Face Value
        BigInteger faceValue = ticket.getEvent().getTicketPrice();
        if (request.getResalePrice() == null || request.getResalePrice().compareTo(BigInteger.ZERO) <= 0) {
            throw new BadRequestException("Resale price must be greater than zero");
        }
        if (request.getResalePrice().compareTo(faceValue) > 0) {
            throw new BadRequestException(String.format(
                    "Anti-scalping: resale price (%s wei) cannot exceed original face value (%s wei)",
                    request.getResalePrice(), faceValue));
        }

        // 5. Prevent duplicate active listing
        Optional<ResaleListing> existingListingOpt = resaleListingRepository.findByTicketId(ticketId);
        if (existingListingOpt.isPresent()) {
            ResaleListing existing = existingListingOpt.get();
            if (existing.getStatus() == ResaleStatus.ACTIVE || existing.getStatus() == ResaleStatus.RESERVED) {
                throw new BadRequestException("Ticket is already listed for resale");
            }
        }

        // 6. Verify blockchain transaction receipt and TicketListedForResale event log
        ResaleListingRecord record = blockchainService.verifyResaleListing(
                request.getTransactionHash(),
                ticket.getTokenId(),
                request.getResalePrice()
        );

        // 7. Handle optional FIFO waitlist reservation
        User reservedBuyerUser = null;
        Instant reservedUntil = null;
        if (record.getReservedBuyer() != null && !record.getReservedBuyer().isBlank()) {
            reservedBuyerUser = userRepository.findByWalletAddressIgnoreCase(record.getReservedBuyer()).orElse(null);
            if (record.getReservedUntil() != null && record.getReservedUntil() > 0) {
                reservedUntil = Instant.ofEpochSecond(record.getReservedUntil());
            }

            // Update waitlist entry if present
            if (reservedBuyerUser != null) {
                Optional<WaitlistEntry> waitlistOpt = waitlistEntryRepository.findByEventIdAndUserId(
                        ticket.getEvent().getId(), reservedBuyerUser.getId());
                if (waitlistOpt.isPresent()) {
                    WaitlistEntry waitlistEntry = waitlistOpt.get();
                    if (waitlistEntry.getStatus() == WaitlistStatus.WAITING) {
                        waitlistEntry.setStatus(WaitlistStatus.OFFERED);
                        waitlistEntry.setNotifiedAt(Instant.now());
                        waitlistEntry.setExpiresAt(reservedUntil);
                        waitlistEntryRepository.save(waitlistEntry);
                    }
                }
            }
        }

        // 8. Update ticket entity status
        ticket.setStatus(TicketStatus.RESALE);
        ticketRepository.save(ticket);

        // 9. Persist ResaleListing entity (or update existing row to maintain 1:1 uniqueness constraint)
        ResaleStatus listingStatus = (reservedBuyerUser != null && reservedUntil != null && Instant.now().isBefore(reservedUntil))
                ? ResaleStatus.RESERVED
                : ResaleStatus.ACTIVE;

        ResaleListing listing;
        if (existingListingOpt.isPresent()) {
            listing = existingListingOpt.get();
            listing.setSeller(ticket.getOwner());
            listing.setResalePrice(request.getResalePrice());
            listing.setStatus(listingStatus);
            listing.setReservedBuyer(reservedBuyerUser);
            listing.setReservedUntil(reservedUntil);
            listing.setOnChainReservationConfirmed(reservedBuyerUser != null);
            listing.setListedAt(Instant.now());
            listing.setSoldAt(null);
            listing.setBuyer(null);
        } else {
            listing = ResaleListing.builder()
                    .ticket(ticket)
                    .seller(ticket.getOwner())
                    .resalePrice(request.getResalePrice())
                    .status(listingStatus)
                    .reservedBuyer(reservedBuyerUser)
                    .reservedUntil(reservedUntil)
                    .onChainReservationConfirmed(reservedBuyerUser != null)
                    .listedAt(Instant.now())
                    .build();
        }

        ResaleListing saved = resaleListingRepository.save(listing);
        log.info("Ticket ID {} (Token #{}) listed for resale at {} wei (listing ID: {})",
                ticket.getId(), ticket.getTokenId(), request.getResalePrice(), saved.getId());

        return ResaleListingResponse.fromEntity(saved);
    }

    /**
     * Inspects reservation expiry and advances FIFO waitlist allocation.
     * If the current reservation window has expired:
     * 1. The previous reserved buyer's waitlist entry is transitioned from OFFERED to EXPIRED.
     * 2. The next eligible buyer in strict FIFO order (status = WAITING) is allocated with a new reservation window (OFFERED).
     * 3. If no waiting buyers exist, the listing is transitioned to ACTIVE (public).
     *
     * PostgreSQL waitlist state reflects platform priority; on-chain contracts without dynamic
     * reservation update functions allow anyone on-chain once expired, which allows the newly
     * allocated buyer to call buyResaleTicket on-chain while the platform blocks unauthorized callers.
     */
    @Transactional
    public ResaleListing checkAndAllocateNextWaitlistBuyer(ResaleListing listing) {
        if (listing.getStatus() != ResaleStatus.RESERVED || listing.getReservedUntil() == null) {
            return listing;
        }

        Instant now = Instant.now();
        if (!now.isAfter(listing.getReservedUntil())) {
            // Current reservation is still active
            return listing;
        }

        Long eventId = listing.getTicket().getEvent().getId();
        User previousBuyer = listing.getReservedBuyer();
        Long tokenId = listing.getTicket().getTokenId();

        // 1. Mark previous buyer's OFFERED waitlist entry as EXPIRED
        if (previousBuyer != null) {
            Optional<WaitlistEntry> prevWaitlistOpt = waitlistEntryRepository.findByEventIdAndUserId(eventId, previousBuyer.getId());
            if (prevWaitlistOpt.isPresent()) {
                WaitlistEntry prevEntry = prevWaitlistOpt.get();
                if (prevEntry.getStatus() == WaitlistStatus.OFFERED) {
                    prevEntry.setStatus(WaitlistStatus.EXPIRED);
                    waitlistEntryRepository.save(prevEntry);
                    log.info("Waitlist reservation window expired for user ID {} on listing ID {}", previousBuyer.getId(), listing.getId());
                }
            }
        }

        // 2. Find next eligible buyer in strict FIFO order (status = WAITING, lowest position)
        Optional<WaitlistEntry> nextBuyerOpt = waitlistEntryRepository
                .findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(eventId, WaitlistStatus.WAITING);

        if (nextBuyerOpt.isPresent()) {
            WaitlistEntry nextEntry = nextBuyerOpt.get();
            User nextUser = nextEntry.getUser();

            // Ensure next buyer is not the seller
            if (!nextUser.getId().equals(listing.getSeller().getId())) {
                try {
                    long durationSeconds = 86400L; // 24 hours
                    ResaleReservationUpdateRecord record = blockchainService.reassignResaleReservation(
                            tokenId, nextUser.getWalletAddress(), durationSeconds
                    );

                    Instant newExpiry = record.getNewReservedUntil() != null && record.getNewReservedUntil() > 0
                            ? Instant.ofEpochSecond(record.getNewReservedUntil())
                            : now.plus(24, ChronoUnit.HOURS);

                    nextEntry.setStatus(WaitlistStatus.OFFERED);
                    nextEntry.setNotifiedAt(now);
                    nextEntry.setExpiresAt(newExpiry);
                    waitlistEntryRepository.save(nextEntry);

                    listing.setReservedBuyer(nextUser);
                    listing.setReservedUntil(newExpiry);
                    listing.setStatus(ResaleStatus.RESERVED);
                    listing.setOnChainReservationConfirmed(true);

                    log.info("Allocated next FIFO waitlist buyer ID {} (queue pos #{}) to listing ID {} until {} (tx: {})",
                            nextUser.getId(), nextEntry.getPosition(), listing.getId(), newExpiry, record.getTransactionHash());

                    return resaleListingRepository.save(listing);
                } catch (Exception e) {
                    log.error("Failed on-chain reservation reassignment for token #{}: {}", tokenId, e.getMessage());
                    // Keep listing safely locked in RESERVED status without confirming on-chain
                    listing.setOnChainReservationConfirmed(false);
                    return resaleListingRepository.save(listing);
                }
            }
        }

        // 3. No waiting buyers remain on the queue: submit authorized transaction clearing reservation
        try {
            ResaleReservationUpdateRecord record = blockchainService.clearResaleReservation(tokenId);

            listing.setReservedBuyer(null);
            listing.setReservedUntil(null);
            listing.setStatus(ResaleStatus.ACTIVE);
            listing.setOnChainReservationConfirmed(true);

            log.info("No waiting buyers remain on waitlist for event ID {}. Cleared on-chain reservation (tx: {}). Listing ID {} is now open to the public.",
                    eventId, record.getTransactionHash(), listing.getId());

            return resaleListingRepository.save(listing);
        } catch (Exception e) {
            log.error("Failed on-chain reservation clearing for token #{}: {}", tokenId, e.getMessage());
            // Failed reservation clearing must NOT expose public purchase. Keep locked in RESERVED.
            listing.setOnChainReservationConfirmed(false);
            return resaleListingRepository.save(listing);
        }
    }

    /**
     * Retrieves an individual resale listing by ID.
     */
    @Transactional
    public ResaleListingResponse getListingById(Long listingId) {
        ResaleListing listing = resaleListingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Resale listing not found: " + listingId));

        listing = checkAndAllocateNextWaitlistBuyer(listing);
        return ResaleListingResponse.fromEntity(listing);
    }

    /**
     * Retrieves active official resale listings with pagination and event filtering.
     */
    @Transactional
    public Page<ResaleListingResponse> getActiveListings(Long eventId, Pageable pageable) {
        List<ResaleStatus> activeStatuses = List.of(ResaleStatus.ACTIVE, ResaleStatus.RESERVED);

        Page<ResaleListing> listingsPage;
        if (eventId != null) {
            listingsPage = resaleListingRepository.findByTicketEventIdAndStatusIn(eventId, activeStatuses, pageable);
        } else {
            listingsPage = resaleListingRepository.findByStatusIn(activeStatuses, pageable);
        }

        return listingsPage.map(listing -> {
            listing = checkAndAllocateNextWaitlistBuyer(listing);
            return ResaleListingResponse.fromEntity(listing);
        });
    }

    /**
     * Purchases a ticket listed on official resale.
     */
    @Transactional
    public ResaleListingResponse purchaseListing(Long listingId, PurchaseResaleRequest request, Long buyerUserId) {
        // Acquire pessimistic write lock on the listing
        ResaleListing listing = resaleListingRepository.findByIdWithLock(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Resale listing not found: " + listingId));

        // Auto-advance waitlist reservation if previous buyer's window expired
        listing = checkAndAllocateNextWaitlistBuyer(listing);

        User buyer = userRepository.findById(buyerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Buyer not found: " + buyerUserId));

        // 1. Buyer must have a linked Ethereum wallet
        if (buyer.getWalletAddress() == null || buyer.getWalletAddress().isBlank()) {
            throw new BadRequestException("Must link an Ethereum wallet before purchasing a resale ticket");
        }

        // 2. Buyer cannot purchase their own listing
        if (buyer.getId().equals(listing.getSeller().getId())) {
            throw new BadRequestException("Seller cannot purchase own ticket");
        }

        // 3. Listing must be ACTIVE or RESERVED
        if (listing.getStatus() != ResaleStatus.ACTIVE && listing.getStatus() != ResaleStatus.RESERVED) {
            throw new BadRequestException("Resale listing is not active (current status: " + listing.getStatus() + ")");
        }

        // 4. FIFO Waitlist Exclusivity Check
        if (listing.getStatus() == ResaleStatus.RESERVED) {
            if (listing.getReservedUntil() != null && Instant.now().isBefore(listing.getReservedUntil())) {
                if (listing.getReservedBuyer() != null && !listing.getReservedBuyer().getId().equals(buyer.getId())) {
                    throw new BadRequestException(
                            "Ticket is temporarily reserved for waitlist buyer until " + listing.getReservedUntil());
                }
            } else {
                throw new BadRequestException(
                        "Reservation has expired and is awaiting on-chain reassignment or clearing. Public purchase is not permitted.");
            }
        }

        // 5. Prevent duplicate transaction replay
        if (ticketRepository.existsByTransactionHash(request.getTransactionHash())) {
            throw new BadRequestException("Transaction hash has already been processed: " + request.getTransactionHash());
        }

        // 6. Verify blockchain transaction receipt and TicketResold event log
        ResalePurchaseRecord record = blockchainService.verifyResalePurchase(
                request.getTransactionHash(),
                listing.getTicket().getTokenId(),
                listing.getSeller().getWalletAddress(),
                buyer.getWalletAddress(),
                listing.getResalePrice()
        );

        // 7. Update ResaleListing entity
        listing.setStatus(ResaleStatus.SOLD);
        listing.setBuyer(buyer);
        listing.setSoldAt(Instant.now());
        ResaleListing updatedListing = resaleListingRepository.save(listing);

        // 8. Update Ticket entity ownership and status
        Ticket ticket = listing.getTicket();
        ticket.setOwner(buyer);
        ticket.setStatus(TicketStatus.CONFIRMED);
        ticket.setTransactionHash(request.getTransactionHash());
        ticket.setPricePaid(listing.getResalePrice());
        ticket.setPurchasedAt(Instant.now());
        ticketRepository.save(ticket);

        // 9. If buyer was in the waitlist for this event, mark status as PURCHASED
        Optional<WaitlistEntry> waitlistOpt = waitlistEntryRepository.findByEventIdAndUserId(
                ticket.getEvent().getId(), buyer.getId());
        if (waitlistOpt.isPresent()) {
            WaitlistEntry we = waitlistOpt.get();
            we.setStatus(WaitlistStatus.PURCHASED);
            waitlistEntryRepository.save(we);
        }

        log.info("Ticket ID {} (Token #{}) successfully resold from user ID {} to user ID {} for {} wei (tx: {})",
                ticket.getId(), ticket.getTokenId(), listing.getSeller().getId(), buyer.getId(),
                listing.getResalePrice(), request.getTransactionHash());

        return ResaleListingResponse.fromEntity(updatedListing);
    }

    /**
     * Cancels an active resale listing on-chain and updates DB state.
     */
    @Transactional
    public ResaleListingResponse cancelListing(Long listingId, CancelResaleRequest request, Long userId) {
        ResaleListing listing = resaleListingRepository.findByIdWithLock(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Resale listing not found: " + listingId));

        if (!listing.getSeller().getId().equals(userId)) {
            throw new ForbiddenException("Only the seller can cancel this resale listing");
        }

        if (listing.getStatus() != ResaleStatus.ACTIVE && listing.getStatus() != ResaleStatus.RESERVED) {
            throw new BadRequestException("Cannot cancel listing with status: " + listing.getStatus());
        }

        // Verify on-chain ResaleListingCancelled event log
        blockchainService.verifyResaleListingCancellation(request.getTransactionHash(), listing.getTicket().getTokenId());

        listing.setStatus(ResaleStatus.CANCELLED);
        ResaleListing updated = resaleListingRepository.save(listing);

        Ticket ticket = listing.getTicket();
        ticket.setStatus(TicketStatus.CONFIRMED);
        ticketRepository.save(ticket);

        // Reset waitlist offer if applicable
        if (listing.getReservedBuyer() != null) {
            Optional<WaitlistEntry> waitlistOpt = waitlistEntryRepository.findByEventIdAndUserId(
                    ticket.getEvent().getId(), listing.getReservedBuyer().getId());
            if (waitlistOpt.isPresent() && waitlistOpt.get().getStatus() == WaitlistStatus.OFFERED) {
                WaitlistEntry we = waitlistOpt.get();
                we.setStatus(WaitlistStatus.WAITING);
                we.setExpiresAt(null);
                waitlistEntryRepository.save(we);
            }
        }

        log.info("Resale listing ID {} cancelled by seller user ID {}", listingId, userId);
        return ResaleListingResponse.fromEntity(updated);
    }
}

