package com.aegis.event.entity;

import com.aegis.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Event entity representing ticketed events created by organizers.
 * Source of truth: Flyway migration V2__create_events_table.sql.
 */
@Entity
@Table(name = "events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organizer_id", nullable = false)
    private User organizer;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private String venue;

    @Column(name = "event_date", nullable = false)
    private Instant eventDate;

    /**
     * Original face-value price in atomic wei (lossless EVM uint256 precision).
     * Mapped from PostgreSQL NUMERIC(78, 0) to Java BigInteger.
     */
    @Column(name = "ticket_price", precision = 78, scale = 0, nullable = false)
    private BigInteger ticketPrice;

    @Column(name = "max_tickets", nullable = false)
    private Integer maxTickets;

    @Column(name = "tickets_sold", nullable = false)
    @Builder.Default
    private Integer ticketsSold = 0;

    @Column(name = "blockchain_event_id", unique = true, length = 66)
    private String blockchainEventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EventStatus status = EventStatus.DRAFT;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.ticketsSold == null) {
            this.ticketsSold = 0;
        }
        if (this.status == null) {
            this.status = EventStatus.DRAFT;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
