package com.aegis.ticket.entity;

import com.aegis.event.entity.Event;
import com.aegis.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Ticket entity representing admission rights to an event, linked to an ERC-721 token on Sepolia.
 * Source of truth: Flyway migration V3__create_tickets_table.sql.
 */
@Entity
@Table(name = "tickets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "token_id", unique = true)
    private Long tokenId;

    @Column(name = "transaction_hash", length = 66)
    private String transactionHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TicketStatus status = TicketStatus.PENDING;

    /**
     * Price paid in atomic wei (lossless EVM uint256 precision).
     * Mapped from PostgreSQL NUMERIC(78, 0) to Java BigInteger.
     */
    @Column(name = "price_paid", precision = 78, scale = 0, nullable = false)
    private BigInteger pricePaid;

    @Column(name = "reserved_until")
    private Instant reservedUntil;

    @Column(name = "purchased_at")
    private Instant purchasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = TicketStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
