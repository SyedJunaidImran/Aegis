package com.aegis.resale.entity;

import com.aegis.ticket.entity.Ticket;
import com.aegis.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Resale listing entity representing tickets listed on the official secondary marketplace.
 * Source of truth: Flyway migration V4__create_resale_listings_table.sql.
 */
@Entity
@Table(name = "resale_listings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResaleListing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", unique = true, nullable = false)
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_id", nullable = false)
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserved_buyer_id")
    private User reservedBuyer;

    /**
     * Resale asking price in atomic wei (lossless EVM uint256 precision).
     * Enforced to be <= original ticket_price.
     * Mapped from PostgreSQL NUMERIC(78, 0) to Java BigInteger.
     */
    @Column(name = "resale_price", precision = 78, scale = 0, nullable = false)
    private BigInteger resalePrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ResaleStatus status = ResaleStatus.ACTIVE;

    @Column(name = "reserved_until")
    private Instant reservedUntil;

    @Column(name = "listed_at", nullable = false, updatable = false)
    private Instant listedAt;

    @Column(name = "sold_at")
    private Instant soldAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    @Transient
    private Boolean onChainReservationConfirmed;

    @PrePersist
    protected void onCreate() {
        if (this.listedAt == null) {
            this.listedAt = Instant.now();
        }
        if (this.status == null) {
            this.status = ResaleStatus.ACTIVE;
        }
    }
}

