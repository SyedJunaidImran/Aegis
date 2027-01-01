package com.aegis.user.entity;

/**
 * User authorization roles in the Aegis platform.
 * Matches values stored in the users table 'role' column.
 */
public enum Role {
    ROLE_USER,
    ROLE_ORGANIZER,
    ROLE_ADMIN
}
