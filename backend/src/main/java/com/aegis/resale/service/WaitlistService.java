package com.aegis.resale.service;

import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.ForbiddenException;
import com.aegis.common.exception.ResourceNotFoundException;
import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.repository.EventRepository;
import com.aegis.resale.dto.NextWaitlistBuyerResponse;
import com.aegis.resale.dto.WaitlistEntryResponse;
import com.aegis.resale.entity.ResaleListing;
import com.aegis.resale.entity.ResaleStatus;
import com.aegis.resale.entity.WaitlistEntry;
import com.aegis.resale.entity.WaitlistStatus;
import com.aegis.resale.repository.ResaleListingRepository;
import com.aegis.resale.repository.WaitlistEntryRepository;
import com.aegis.ticket.entity.TicketStatus;
import com.aegis.ticket.repository.TicketRepository;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Service managing FIFO waitlist queuing, position assignment, and reserved allocations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WaitlistService {

    private final WaitlistEntryRepository waitlistEntryRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final ResaleListingRepository resaleListingRepository;
    private final TicketRepository ticketRepository;

    /**
     * Joins the event waitlist. Serializes queue assignment via pessimistic write lock
     * on the event to guarantee strict monotonically increasing FIFO position numbers.
     */
    @Transactional
    public WaitlistEntryResponse joinWaitlist(Long eventId, Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (user.getWalletAddress() == null || user.getWalletAddress().isBlank()) {
            throw new BadRequestException("Must link an Ethereum wallet before joining the waitlist");
        }

        // Acquire pessimistic write lock on the event to serialize concurrent waitlist joins
        Event event = eventRepository.findByIdWithLock(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Cannot join waitlist for a cancelled event");
        }
        if (event.getStatus() != EventStatus.ACTIVE && event.getStatus() != EventStatus.SOLD_OUT) {
            throw new BadRequestException("Event is not eligible for waitlisting (status: " + event.getStatus() + ")");
        }

        int sold = event.getTicketsSold() != null ? event.getTicketsSold() : 0;
        int max = event.getMaxTickets() != null ? event.getMaxTickets() : 0;
        if (sold < max) {
            throw new BadRequestException("Waitlist is available only when the event is sold out.");
        }

        Optional<WaitlistEntry> existingOpt = waitlistEntryRepository.findByEventIdAndUserId(eventId, userId);
        if (existingOpt.isPresent()) {
            WaitlistEntry existing = existingOpt.get();
            if (existing.getStatus() == WaitlistStatus.WAITING || existing.getStatus() == WaitlistStatus.OFFERED) {
                throw new BadRequestException("User already has an active waitlist entry for this event");
            }
            if (existing.getStatus() == WaitlistStatus.PURCHASED) {
                throw new BadRequestException("User has already purchased a ticket for this event");
            }

            // If CANCELLED or EXPIRED, re-queue at end of line
            Integer maxPos = waitlistEntryRepository.findMaxPositionByEventId(eventId);
            int newPosition = (maxPos != null ? maxPos : 0) + 1;

            existing.setPosition(newPosition);
            existing.setStatus(WaitlistStatus.WAITING);
            existing.setJoinedAt(Instant.now());
            existing.setNotifiedAt(null);
            existing.setExpiresAt(null);

            WaitlistEntry saved = waitlistEntryRepository.save(existing);
            long ahead = waitlistEntryRepository.countByEventIdAndStatusAndPositionLessThan(
                    eventId, WaitlistStatus.WAITING, newPosition);

            log.info("Re-queued user ID {} in waitlist for event ID {} at position {}", userId, eventId, newPosition);
            return WaitlistEntryResponse.fromEntity(saved, (int) ahead, null);
        }

        Integer maxPos = waitlistEntryRepository.findMaxPositionByEventId(eventId);
        int nextPosition = (maxPos != null ? maxPos : 0) + 1;

        WaitlistEntry entry = WaitlistEntry.builder()
                .event(event)
                .user(user)
                .position(nextPosition)
                .status(WaitlistStatus.WAITING)
                .joinedAt(Instant.now())
                .build();

        WaitlistEntry saved = waitlistEntryRepository.save(entry);
        long ahead = waitlistEntryRepository.countByEventIdAndStatusAndPositionLessThan(
                eventId, WaitlistStatus.WAITING, nextPosition);

        log.info("User ID {} joined waitlist for event ID {} at position {}", userId, eventId, nextPosition);
        return WaitlistEntryResponse.fromEntity(saved, (int) ahead, null);
    }

    /**
     * Retrieves the authenticated user's waitlist status, queue position, and any active reservation.
     */
    @Transactional
    public WaitlistEntryResponse getUserWaitlistStatus(Long eventId, Long userId) {
        WaitlistEntry entry = waitlistEntryRepository.findByEventIdAndUserId(eventId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format("No waitlist entry found for user ID %d on event ID %d", userId, eventId)));

        // Check if reservation window has expired
        if (entry.getStatus() == WaitlistStatus.OFFERED && entry.getExpiresAt() != null) {
            if (Instant.now().isAfter(entry.getExpiresAt())) {
                log.info("Waitlist offer expired for user ID {} on event ID {}", userId, eventId);
                entry.setStatus(WaitlistStatus.EXPIRED);
                waitlistEntryRepository.save(entry);
            }
        }

        long ahead = 0;
        if (entry.getStatus() == WaitlistStatus.WAITING) {
            ahead = waitlistEntryRepository.countByEventIdAndStatusAndPositionLessThan(
                    eventId, WaitlistStatus.WAITING, entry.getPosition());
        }

        Long offeredListingId = null;
        if (entry.getStatus() == WaitlistStatus.OFFERED) {
            List<ResaleListing> offeredListings = resaleListingRepository.findByReservedBuyerIdAndStatus(userId, ResaleStatus.RESERVED);
            if (!offeredListings.isEmpty()) {
                offeredListingId = offeredListings.get(0).getId();
            }
        }

        return WaitlistEntryResponse.fromEntity(entry, (int) ahead, offeredListingId);
    }

    /**
     * Retrieves the next eligible FIFO waitlist buyer for ticket sellers allocating waitlist reservations.
     * Restricted strictly to: Event Organizer, Admin, or verified ticket owners of this event.
     */
    @Transactional(readOnly = true)
    public Optional<NextWaitlistBuyerResponse> getNextWaitlistBuyer(Long eventId, Long callerUserId) {
        User caller = userRepository.findById(callerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + callerUserId));

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + eventId));

        // Strict authorization check: Only event organizer, admin, or ticket owner of this event
        boolean isOrganizer = event.getOrganizer() != null && event.getOrganizer().getId().equals(callerUserId);
        boolean isAdmin = caller.getRole() == Role.ROLE_ADMIN;
        boolean isTicketOwner = ticketRepository.existsByEventIdAndOwnerIdAndStatus(eventId, callerUserId, TicketStatus.CONFIRMED);

        if (!isOrganizer && !isAdmin && !isTicketOwner) {
            log.warn("Unauthorized attempt by user ID {} to access waitlist buyer info for event ID {}", callerUserId, eventId);
            throw new ForbiddenException("Access denied: You are not authorized to view waitlist information for this event.");
        }

        return waitlistEntryRepository.findFirstByEventIdAndStatusOrderByPositionAscJoinedAtAsc(
                eventId, WaitlistStatus.WAITING
        ).map(entry -> NextWaitlistBuyerResponse.builder()
                .waitlistEntryId(entry.getId())
                .userId(entry.getUser().getId())
                .walletAddress(entry.getUser().getWalletAddress())
                .position(entry.getPosition())
                .build());
    }

    /**
     * Cancels an active waitlist entry for the user.
     */
    @Transactional
    public void leaveWaitlist(Long eventId, Long userId) {
        WaitlistEntry entry = waitlistEntryRepository.findByEventIdAndUserId(eventId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("No waitlist entry found for event ID " + eventId));

        if (entry.getStatus() == WaitlistStatus.WAITING || entry.getStatus() == WaitlistStatus.OFFERED) {
            entry.setStatus(WaitlistStatus.CANCELLED);
            waitlistEntryRepository.save(entry);
            log.info("User ID {} cancelled waitlist entry for event ID {}", userId, eventId);
        }
    }
}

