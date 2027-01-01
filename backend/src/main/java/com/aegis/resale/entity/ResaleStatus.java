package com.aegis.resale.entity;

/**
 * Lifecycle states of an official resale listing in the Aegis marketplace.
 * Matches values stored in the resale_listings table 'status' column.
 */
public enum ResaleStatus {
    ACTIVE,
    RESERVED,
    SOLD,
    CANCELLED
}

