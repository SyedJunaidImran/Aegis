package com.aegis.event.entity;

/**
 * Lifecycle states of an event in the Aegis platform.
 * Matches values stored in the events table 'status' column.
 */
public enum EventStatus {
    DRAFT,
    ACTIVE,
    SOLD_OUT,
    COMPLETED,
    CANCELLED
}
