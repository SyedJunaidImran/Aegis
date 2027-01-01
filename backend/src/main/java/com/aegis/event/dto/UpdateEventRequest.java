package com.aegis.event.dto;

import com.aegis.event.entity.EventStatus;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Request payload for updating an existing event.
 * Partial updates are supported: non-null fields will update corresponding properties.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateEventRequest {

    @Size(max = 255, message = "Title cannot exceed 255 characters")
    @JsonAlias({"title", "name"})
    private String title;

    @Size(max = 5000, message = "Description cannot exceed 5000 characters")
    private String description;

    @Size(max = 255, message = "Venue cannot exceed 255 characters")
    @JsonAlias({"venue", "location"})
    private String venue;

    @JsonAlias({"eventDate", "date"})
    private Instant eventDate;

    /**
     * Updated ticket price in wei. Cannot be negative.
     */
    @PositiveOrZero(message = "Ticket price cannot be negative")
    @JsonAlias({"ticketPrice", "price"})
    private BigInteger ticketPrice;

    /**
     * Updated maximum ticket capacity. Must be >= 1.
     */
    @Min(value = 1, message = "Capacity must be a positive integer greater than zero")
    @JsonAlias({"maxTickets", "ticketCapacity", "capacity", "totalCapacity"})
    private Integer maxTickets;

    /**
     * Updated lifecycle status.
     */
    private EventStatus status;
}

