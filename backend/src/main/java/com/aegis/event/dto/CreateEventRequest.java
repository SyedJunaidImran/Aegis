package com.aegis.event.dto;

import com.aegis.event.entity.EventStatus;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Request payload for creating a new event.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateEventRequest {

    @NotBlank(message = "Event title or name is required")
    @Size(max = 255, message = "Title cannot exceed 255 characters")
    @JsonAlias({"title", "name"})
    private String title;

    @Size(max = 5000, message = "Description cannot exceed 5000 characters")
    private String description;

    @NotBlank(message = "Venue or location is required")
    @Size(max = 255, message = "Venue cannot exceed 255 characters")
    @JsonAlias({"venue", "location"})
    private String venue;

    @NotNull(message = "Event date is required")
    @Future(message = "Event date must be in the future")
    @JsonAlias({"eventDate", "date"})
    private Instant eventDate;

    /**
     * Face-value ticket price in atomic wei (lossless uint256 precision).
     */
    @NotNull(message = "Ticket price is required")
    @PositiveOrZero(message = "Ticket price cannot be negative")
    @JsonAlias({"ticketPrice", "price"})
    private BigInteger ticketPrice;

    @NotNull(message = "Ticket capacity is required")
    @Min(value = 1, message = "Capacity must be a positive integer greater than zero")
    @JsonAlias({"maxTickets", "ticketCapacity", "capacity", "totalCapacity"})
    private Integer maxTickets;

    /**
     * Optional initial status (defaults to ACTIVE for immediately listable events).
     */
    private EventStatus status;
}

