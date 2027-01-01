package com.aegis.verification.entity;

import com.aegis.ticket.entity.Ticket;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Used nonce cache entity for dynamic QR verification replay protection.
 * Source of truth: Flyway migration V6__create_used_nonces_table.sql.
 */
@Entity
@Table(name = "used_nonces")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UsedNonce {

    @Id
    @Column(length = 64)
    private String nonce;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(name = "consumed_at", nullable = false, updatable = false)
    private Instant consumedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @PrePersist
    protected void onCreate() {
        if (this.consumedAt == null) {
            this.consumedAt = Instant.now();
        }
    }
}

