package com.aegis.resale.entity;

/**
 * Lifecycle states of an entry in the FIFO waitlist queue.
 * Matches values stored in the waitlist_entries table 'status' column.
 */
public enum WaitlistStatus {
    WAITING,
    OFFERED,
    PURCHASED,
    EXPIRED,
    CANCELLED
}

