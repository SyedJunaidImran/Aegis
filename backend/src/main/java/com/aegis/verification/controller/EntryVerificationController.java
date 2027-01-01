package com.aegis.verification.controller;

import com.aegis.auth.security.UserPrincipal;
import com.aegis.verification.dto.EntryVerificationRequest;
import com.aegis.verification.dto.EntryVerificationResponse;
import com.aegis.verification.service.EntryVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for gate staff admission verification and on-chain check-in.
 */
@RestController
@RequiredArgsConstructor
public class EntryVerificationController {

    private final EntryVerificationService entryVerificationService;

    /**
     * Verifies admission QR code presented by an attendee and performs on-chain entry check-in.
     * Restricted to authenticated organizers and platform administrators.
     * POST /api/v1/entry/verify
     */
    @PostMapping("/api/v1/entry/verify")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public ResponseEntity<EntryVerificationResponse> verifyEntry(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody EntryVerificationRequest request
    ) {
        EntryVerificationResponse response = entryVerificationService.verifyEntry(request, principal.getId());
        return ResponseEntity.ok(response);
    }
}

