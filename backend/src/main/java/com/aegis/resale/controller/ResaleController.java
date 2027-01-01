package com.aegis.resale.controller;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.resale.dto.CancelResaleRequest;
import com.aegis.resale.dto.CreateResaleListingRequest;
import com.aegis.resale.dto.PurchaseResaleRequest;
import com.aegis.resale.dto.ResaleListingResponse;
import com.aegis.resale.service.ResaleService;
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
 * REST controller for official ticket resale operations and marketplace browsing.
 */
@RestController
@RequiredArgsConstructor
public class ResaleController {

    private final ResaleService resaleService;

    /**
     * Lists a confirmed ticket on the official secondary resale marketplace.
     */
    @PostMapping("/api/v1/tickets/{ticketId}/resale")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ResaleListingResponse> createListing(
            @PathVariable Long ticketId,
            @Valid @RequestBody CreateResaleListingRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ResaleListingResponse response = resaleService.createListing(ticketId, request, userPrincipal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Publicly browse active official resale listings with pagination and event filtering.
     */
    @GetMapping("/api/v1/resale")
    public ResponseEntity<Page<ResaleListingResponse>> getActiveListings(
            @RequestParam(required = false) Long eventId,
            @PageableDefault(size = 20, sort = "listedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<ResaleListingResponse> listings = resaleService.getActiveListings(eventId, pageable);
        return ResponseEntity.ok(listings);
    }

    /**
     * Retrieves an individual resale listing by ID.
     */
    @GetMapping("/api/v1/resale/{listingId}")
    public ResponseEntity<ResaleListingResponse> getListingById(@PathVariable Long listingId) {
        ResaleListingResponse listing = resaleService.getListingById(listingId);
        return ResponseEntity.ok(listing);
    }

    /**
     * Purchases a ticket listed on official resale.
     */
    @PostMapping("/api/v1/resale/{listingId}/purchase")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ResaleListingResponse> purchaseListing(
            @PathVariable Long listingId,
            @Valid @RequestBody PurchaseResaleRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ResaleListingResponse response = resaleService.purchaseListing(listingId, request, userPrincipal.getId());
        return ResponseEntity.ok(response);
    }

    /**
     * Cancels an active resale listing on-chain and in DB.
     */
    @PostMapping("/api/v1/resale/{listingId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ResaleListingResponse> cancelListing(
            @PathVariable Long listingId,
            @Valid @RequestBody CancelResaleRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ResaleListingResponse response = resaleService.cancelListing(listingId, request, userPrincipal.getId());
        return ResponseEntity.ok(response);
    }
}

