package com.aegis.ticket.entity;

/**
 * Lifecycle states of a ticket in the Aegis platform.
 * Matches values stored in the tickets table 'status' column.
 */
public enum TicketStatus {
    PENDING,
    CONFIRMED,
    FAILED,
    EXPIRED,
    RESALE,
    USED
}
