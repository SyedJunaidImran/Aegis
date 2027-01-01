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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;

/**
 * Service managing lifecycle, validation, permissions, and status transitions for events.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BlockchainService blockchainService;

    /**
     * Creates a new event for an authenticated organizer or administrator.
     */
    @Transactional
    public EventResponse createEvent(UserPrincipal principal, CreateEventRequest request) {
        User organizer = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", principal.getId()));

        if (organizer.getRole() != Role.ROLE_ORGANIZER && organizer.getRole() != Role.ROLE_ADMIN) {
            log.warn("Unauthorized event creation attempt by user ID {} with role {}", organizer.getId(), organizer.getRole());
            throw new ForbiddenException("Only registered organizers or administrators can create events");
        }

        // Validate event date
        if (request.getEventDate() == null || !request.getEventDate().isAfter(Instant.now())) {
            throw new BadRequestException("Event date must be in the future");
        }

        // Validate ticket price
        if (request.getTicketPrice() == null || request.getTicketPrice().compareTo(BigInteger.ZERO) < 0) {
            throw new BadRequestException("Ticket price cannot be negative");
        }

        // Validate ticket capacity
        if (request.getMaxTickets() == null || request.getMaxTickets() <= 0) {
            throw new BadRequestException("Capacity must be a positive integer greater than zero");
        }

        // Determine initial status
        EventStatus initialStatus = EventStatus.ACTIVE;
        if (request.getStatus() != null) {
            if (request.getStatus() != EventStatus.DRAFT && request.getStatus() != EventStatus.ACTIVE) {
                throw new BadRequestException("Initial event status must be DRAFT or ACTIVE");
            }
            initialStatus = request.getStatus();
        }

        Event event = Event.builder()
                .organizer(organizer)
                .title(request.getTitle().trim())
                .description(request.getDescription())
                .venue(request.getVenue().trim())
                .eventDate(request.getEventDate())
                .ticketPrice(request.getTicketPrice())
                .maxTickets(request.getMaxTickets())
                .ticketsSold(0)
                .status(initialStatus)
                .build();

        event = eventRepository.save(event);
        log.info("Created event ID {} ('{}') for organizer ID {}", event.getId(), event.getTitle(), organizer.getId());

        return EventResponse.fromEntity(event);
    }

    /**
     * Lists events supporting pagination, sorting, and optional status/organizer filtering.
     * Publicly accessible.
     */
    @Transactional(readOnly = true)
    public Page<EventResponse> listEvents(EventStatus status, Long organizerId, Pageable pageable) {
        Page<Event> eventPage;

        if (organizerId != null) {
            eventPage = eventRepository.findByOrganizerId(organizerId, pageable);
        } else if (status != null) {
            eventPage = eventRepository.findByStatus(status, pageable);
        } else {
            // Return available public events by default (ACTIVE and SOLD_OUT)
            eventPage = eventRepository.findByStatusIn(
                    List.of(EventStatus.ACTIVE, EventStatus.SOLD_OUT, EventStatus.DRAFT),
                    pageable
            );
        }

        return eventPage.map(EventResponse::fromEntity);
    }

    /**
     * Retrieves detailed information for a single event by ID.
     */
    @Transactional(readOnly = true)
    public EventResponse getEventById(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        return EventResponse.fromEntity(event);
    }

    /**
     * Updates an existing event. Only the owning organizer or an admin may execute updates.
     */
    @Transactional
    public EventResponse updateEvent(UserPrincipal principal, Long eventId, UpdateEventRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        validateOwnershipOrAdmin(principal, event, "modify");

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Cannot update a cancelled event");
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new BadRequestException("Cannot update a completed event");
        }

        // Update Title
        if (request.getTitle() != null) {
            if (request.getTitle().trim().isEmpty()) {
                throw new BadRequestException("Event title cannot be empty");
            }
            event.setTitle(request.getTitle().trim());
        }

        // Update Description
        if (request.getDescription() != null) {
            event.setDescription(request.getDescription());
        }

        // Update Venue / Location
        if (request.getVenue() != null) {
            if (request.getVenue().trim().isEmpty()) {
                throw new BadRequestException("Venue cannot be empty");
            }
            event.setVenue(request.getVenue().trim());
        }

        // Update Event Date
        if (request.getEventDate() != null) {
            if (!request.getEventDate().isAfter(Instant.now())) {
                throw new BadRequestException("Updated event date must be in the future");
            }
            event.setEventDate(request.getEventDate());
        }

        int currentSold = event.getTicketsSold() != null ? event.getTicketsSold() : 0;

        // Update Ticket Price (Wei)
        if (request.getTicketPrice() != null) {
            if (request.getTicketPrice().compareTo(BigInteger.ZERO) < 0) {
                throw new BadRequestException("Ticket price cannot be negative");
            }
            if (!request.getTicketPrice().equals(event.getTicketPrice())) {
                if (currentSold > 0 || event.getBlockchainEventId() != null) {
                    throw new BadRequestException("Cannot modify ticket price after tickets have been sold or registered on-chain");
                }
                event.setTicketPrice(request.getTicketPrice());
            }
        }

        // Update Capacity / Max Tickets
        if (request.getMaxTickets() != null) {
            if (request.getMaxTickets() <= 0) {
                throw new BadRequestException("Capacity must be a positive integer greater than zero");
            }
            if (request.getMaxTickets() < currentSold) {
                throw new BadRequestException(String.format(
                        "Cannot reduce event capacity (%d) below already sold tickets (%d)",
                        request.getMaxTickets(), currentSold));
            }
            event.setMaxTickets(request.getMaxTickets());

            // If capacity increased from SOLD_OUT, re-open event to ACTIVE
            if (event.getStatus() == EventStatus.SOLD_OUT && request.getMaxTickets() > currentSold) {
                event.setStatus(EventStatus.ACTIVE);
            }
        }

        // Update Status
        if (request.getStatus() != null && request.getStatus() != event.getStatus()) {
            validateStatusTransition(event, request.getStatus());
            event.setStatus(request.getStatus());
        }

        event = eventRepository.save(event);
        log.info("Updated event ID {} ('{}') by user ID {}", event.getId(), event.getTitle(), principal.getId());

        return EventResponse.fromEntity(event);
    }

    /**
     * Cancels an event. Only the owning organizer or an admin may cancel.
     */
    @Transactional
    public EventResponse cancelEvent(UserPrincipal principal, Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        validateOwnershipOrAdmin(principal, event, "cancel");

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Event is already cancelled");
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new BadRequestException("Cannot cancel an event that has already been completed");
        }

        event.setStatus(EventStatus.CANCELLED);
        event = eventRepository.save(event);

        log.warn("Cancelled event ID {} ('{}') by user ID {}", event.getId(), event.getTitle(), principal.getId());

        return EventResponse.fromEntity(event);
    }

    /**
     * Registers an existing event on the blockchain by verifying the on-chain registerEvent transaction receipt.
     */
    @Transactional
    public EventResponse registerEventOnChain(UserPrincipal principal, Long eventId, RegisterOnChainRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event", "id", eventId));

        validateOwnershipOrAdmin(principal, event, "register on-chain");

        User organizer = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", principal.getId()));

        if (organizer.getWalletAddress() == null || organizer.getWalletAddress().trim().isEmpty()) {
            throw new BadRequestException("You must link a verified Ethereum wallet to your organizer account before registering events on-chain");
        }

        if (event.getBlockchainEventId() != null && !event.getBlockchainEventId().trim().isEmpty()) {
            throw new BadRequestException("Event is already registered on blockchain with transaction: " + event.getBlockchainEventId());
        }

        String txHash = request.getTransactionHash().trim();
        if (eventRepository.findByBlockchainEventId(txHash).isPresent()) {
            throw new BadRequestException("Transaction hash is already associated with another registered event: " + txHash);
        }

        EventRegistrationRecord record = blockchainService.verifyEventRegistration(
                txHash,
                eventId,
                organizer.getWalletAddress()
        );

        event.setBlockchainEventId(txHash);
        if (event.getStatus() == EventStatus.DRAFT) {
            event.setStatus(EventStatus.ACTIVE);
        }
        event = eventRepository.save(event);

        log.info("Successfully registered event ID {} on-chain (tx: {}, capacity: {}, price: {} wei)",
                event.getId(), txHash, record.getMaxTickets(), record.getTicketPrice());

        return EventResponse.fromEntity(event);
    }

    private void validateOwnershipOrAdmin(UserPrincipal principal, Event event, String action) {
        boolean isOwner = event.getOrganizer().getId().equals(principal.getId());
        boolean isAdmin = principal.getRole() == Role.ROLE_ADMIN;

        if (!isOwner && !isAdmin) {
            log.warn("Access denied: User ID {} attempted to {} event ID {} owned by organizer ID {}",
                    principal.getId(), action, event.getId(), event.getOrganizer().getId());
            throw new ForbiddenException("You do not have permission to " + action + " this event");
        }
    }

    private void validateStatusTransition(Event event, EventStatus newStatus) {
        EventStatus current = event.getStatus();

        if (current == EventStatus.CANCELLED || current == EventStatus.COMPLETED) {
            throw new BadRequestException(String.format("Cannot transition from terminal state %s to %s", current, newStatus));
        }

        int currentSold = event.getTicketsSold() != null ? event.getTicketsSold() : 0;

        switch (current) {
            case DRAFT -> {
                if (newStatus != EventStatus.ACTIVE && newStatus != EventStatus.CANCELLED) {
                    throw new BadRequestException("Draft events can only transition to ACTIVE or CANCELLED");
                }
            }
            case ACTIVE -> {
                if (newStatus == EventStatus.DRAFT && currentSold > 0) {
                    throw new BadRequestException("Cannot revert event to DRAFT after tickets have been sold");
                }
            }
            case SOLD_OUT -> {
                if (newStatus == EventStatus.ACTIVE) {
                    if (event.getMaxTickets() <= currentSold) {
                        throw new BadRequestException("Cannot mark sold-out event as ACTIVE without increasing capacity");
                    }
                }
            }
            default -> throw new BadRequestException("Invalid status transition from " + current + " to " + newStatus);
        }
    }
}

