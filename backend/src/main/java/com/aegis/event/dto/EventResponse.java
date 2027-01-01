package com.aegis.event.dto;

import com.aegis.event.entity.Event;
import com.aegis.event.entity.EventStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Public response DTO for Event details and listings.
 * Contains sanitized event data, wei monetary values, and non-sensitive organizer info.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventResponse {

    private Long id;
    private String title;
    private String description;
    private String venue;
    private Instant eventDate;

    /**
     * Original face-value ticket price in atomic wei (lossless uint256 precision).
     */
    private BigInteger ticketPrice;

    private Integer maxTickets;
    private Integer ticketsSold;
    private Integer ticketsAvailable;
    private String blockchainEventId;
    private EventStatus status;
    private OrganizerSummaryResponse organizer;
    private Instant createdAt;
    private Instant updatedAt;

    @JsonProperty("name")
    public String getName() {
        return title;
    }

    @JsonProperty("location")
    public String getLocation() {
        return venue;
    }

    @JsonProperty("ticketCapacity")
    public Integer getTicketCapacity() {
        return maxTickets;
    }

    @JsonProperty("capacity")
    public Integer getCapacity() {
        return maxTickets;
    }

    public static EventResponse fromEntity(Event event) {
        if (event == null) {
            return null;
        }

        int sold = event.getTicketsSold() != null ? event.getTicketsSold() : 0;
        int max = event.getMaxTickets() != null ? event.getMaxTickets() : 0;
        int available = Math.max(0, max - sold);

        return EventResponse.builder()
                .id(event.getId())
                .title(event.getTitle())
                .description(event.getDescription())
                .venue(event.getVenue())
                .eventDate(event.getEventDate())
                .ticketPrice(event.getTicketPrice())
                .maxTickets(event.getMaxTickets())
                .ticketsSold(sold)
                .ticketsAvailable(available)
                .blockchainEventId(event.getBlockchainEventId())
                .status(event.getStatus())
                .organizer(OrganizerSummaryResponse.fromEntity(event.getOrganizer()))
                .createdAt(event.getCreatedAt())
                .updatedAt(event.getUpdatedAt())
                .build();
    }
}

