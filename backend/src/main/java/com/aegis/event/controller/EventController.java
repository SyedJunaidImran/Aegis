package com.aegis.event.controller;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.blockchain.dto.RegisterOnChainRequest;
import com.aegis.event.dto.CreateEventRequest;
import com.aegis.event.dto.EventResponse;
import com.aegis.event.dto.UpdateEventRequest;
import com.aegis.event.entity.EventStatus;
import com.aegis.event.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for event management endpoints.
 */
@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    /**
     * Create event (Organizers & Admins only).
     * POST /api/v1/events
     */
    @PostMapping
    @PreAuthorize("hasRole('ORGANIZER') or hasRole('ADMIN') or hasAuthority('ROLE_ORGANIZER') or hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<EventResponse> createEvent(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateEventRequest request
    ) {
        EventResponse response = eventService.createEvent(principal, request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    /**
     * List events with pagination and sorting. Publicly accessible.
     * GET /api/v1/events
     */
    @GetMapping
    public ResponseEntity<Page<EventResponse>> listEvents(
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) Long organizerId,
            @PageableDefault(size = 20, sort = "eventDate", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        Page<EventResponse> events = eventService.listEvents(status, organizerId, pageable);
        return ResponseEntity.ok(events);
    }

    /**
     * Get single event details by ID. Publicly accessible.
     * GET /api/v1/events/{eventId}
     */
    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> getEventById(@PathVariable Long eventId) {
        EventResponse event = eventService.getEventById(eventId);
        return ResponseEntity.ok(event);
    }

    /**
     * Update event details (Owning organizer or admin only).
     * PUT /api/v1/events/{eventId}
     */
    @PutMapping("/{eventId}")
    public ResponseEntity<EventResponse> updateEvent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long eventId,
            @Valid @RequestBody UpdateEventRequest request
    ) {
        EventResponse response = eventService.updateEvent(principal, eventId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Cancel event (Owning organizer or admin only).
     * PATCH /api/v1/events/{eventId}/cancel
     */
    @PatchMapping("/{eventId}/cancel")
    public ResponseEntity<EventResponse> cancelEvent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long eventId
    ) {
        EventResponse response = eventService.cancelEvent(principal, eventId);
        return ResponseEntity.ok(response);
    }

    /**
     * Register event on-chain via verified transaction receipt (Owning organizer or admin only).
     * POST /api/v1/events/{eventId}/register-on-chain
     */
    @PostMapping("/{eventId}/register-on-chain")
    public ResponseEntity<EventResponse> registerEventOnChain(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long eventId,
            @Valid @RequestBody RegisterOnChainRequest request
    ) {
        EventResponse response = eventService.registerEventOnChain(principal, eventId, request);
        return ResponseEntity.ok(response);
    }
}

