package com.aegis.ticket.controller;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.blockchain.dto.PurchaseTicketRequest;
import com.aegis.ticket.dto.TicketResponse;
import com.aegis.ticket.service.TicketService;
import com.aegis.verification.dto.QrCodeResponse;
import com.aegis.verification.service.QrService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for ticket purchasing, inventory inspection, and verification.
 */
@RestController
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;
    private final QrService qrService;

    /**
     * Book ticket after minting on-chain via MetaMask.
     * POST /api/v1/events/{eventId}/tickets/purchase
     */
    @PostMapping("/api/v1/events/{eventId}/tickets/purchase")
    public ResponseEntity<TicketResponse> purchaseTicket(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long eventId,
            @Valid @RequestBody PurchaseTicketRequest request
    ) {
        TicketResponse response = ticketService.purchaseTicket(principal, eventId, request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    /**
     * List tickets owned by the authenticated user.
     * GET /api/v1/tickets/me
     */
    @GetMapping("/api/v1/tickets/me")
    public ResponseEntity<Page<TicketResponse>> getMyTickets(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20, sort = "purchasedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<TicketResponse> tickets = ticketService.getMyTickets(principal, pageable);
        return ResponseEntity.ok(tickets);
    }

    /**
     * Get specific ticket details by ticket ID.
     * Accessible by ticket owner, event organizer, or admin.
     * GET /api/v1/tickets/{ticketId}
     */
    @GetMapping("/api/v1/tickets/{ticketId}")
    public ResponseEntity<TicketResponse> getTicketById(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long ticketId
    ) {
        TicketResponse ticket = ticketService.getTicketById(principal, ticketId);
        return ResponseEntity.ok(ticket);
    }

    /**
     * Generates a dynamic cryptographic QR code for event admission.
     * Accessible only by the ticket owner.
     * POST /api/v1/tickets/{ticketId}/qr
     */
    @PostMapping("/api/v1/tickets/{ticketId}/qr")
    public ResponseEntity<QrCodeResponse> generateTicketQr(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long ticketId
    ) {
        QrCodeResponse response = qrService.generateTicketQr(ticketId, principal.getId());
        return ResponseEntity.ok(response);
    }
}

