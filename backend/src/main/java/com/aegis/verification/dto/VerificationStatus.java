package com.aegis.verification.dto;

/**
 * Verification outcome status codes returned by the entry verification endpoint.
 */
public enum VerificationStatus {
    VALID,
    EXPIRED,
    ALREADY_USED,
    INVALID_SIGNATURE,
    INVALID_TICKET,
    WRONG_EVENT,
    OWNERSHIP_MISMATCH
}

