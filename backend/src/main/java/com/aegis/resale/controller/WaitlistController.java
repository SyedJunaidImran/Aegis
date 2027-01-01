package com.aegis.resale.controller;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.resale.dto.NextWaitlistBuyerResponse;
import com.aegis.resale.dto.WaitlistEntryResponse;
import com.aegis.resale.service.WaitlistService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for event FIFO waitlist queuing and queue status inquiries.
 */
@RestController
@RequestMapping("/api/v1/events/{eventId}/waitlist")
@RequiredArgsConstructor
public class WaitlistController {

    private final WaitlistService waitlistService;

    /**
     * Joins the event waitlist.
     */
    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<WaitlistEntryResponse> joinWaitlist(
            @PathVariable Long eventId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        WaitlistEntryResponse response = waitlistService.joinWaitlist(eventId, userPrincipal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Retrieves the authenticated user's waitlist status, position, and reservation info.
     */
    @GetMapping("/status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<WaitlistEntryResponse> getWaitlistStatus(
            @PathVariable Long eventId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        WaitlistEntryResponse response = waitlistService.getUserWaitlistStatus(eventId, userPrincipal.getId());
        return ResponseEntity.ok(response);
    }

    /**
     * Retrieves the next eligible FIFO waitlist buyer for ticket sellers allocating reservation.
     * Restricted to: Event Organizer, Admin, or verified ticket owners for this event.
     */
    @GetMapping("/next-buyer")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<NextWaitlistBuyerResponse> getNextWaitlistBuyer(
            @PathVariable Long eventId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        return waitlistService.getNextWaitlistBuyer(eventId, userPrincipal.getId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Leaves the event waitlist.
     */
    @DeleteMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> leaveWaitlist(
            @PathVariable Long eventId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        waitlistService.leaveWaitlist(eventId, userPrincipal.getId());
        return ResponseEntity.noContent().build();
    }
}

