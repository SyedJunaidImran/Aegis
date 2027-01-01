package com.aegis.ticket.dto;

import com.aegis.ticket.entity.Ticket;
import com.aegis.ticket.entity.TicketStatus;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Public response DTO for Ticket details and user ticket inventory.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketResponse {

    private Long id;
    private Long tokenId;
    private TicketStatus status;
    private BigInteger pricePaid;
    private String transactionHash;
    private Instant purchasedAt;
    private Instant createdAt;

    // Associated event summary
    private Long eventId;
    private String eventTitle;
    private String eventVenue;
    private Instant eventDate;

    // Associated owner summary
    private Long ownerId;
    private String ownerName;
    private String ownerEmail;
    private String ownerWalletAddress;

    public static TicketResponse fromEntity(Ticket ticket) {
        if (ticket == null) {
            return null;
        }

        TicketResponseBuilder builder = TicketResponse.builder()
                .id(ticket.getId())
                .tokenId(ticket.getTokenId())
                .status(ticket.getStatus())
                .pricePaid(ticket.getPricePaid())
                .transactionHash(ticket.getTransactionHash())
                .purchasedAt(ticket.getPurchasedAt())
                .createdAt(ticket.getCreatedAt());

        if (ticket.getEvent() != null) {
            builder.eventId(ticket.getEvent().getId())
                    .eventTitle(ticket.getEvent().getTitle())
                    .eventVenue(ticket.getEvent().getVenue())
                    .eventDate(ticket.getEvent().getEventDate());
        }

        if (ticket.getOwner() != null) {
            builder.ownerId(ticket.getOwner().getId())
                    .ownerName(ticket.getOwner().getFullName())
                    .ownerEmail(ticket.getOwner().getEmail())
                    .ownerWalletAddress(ticket.getOwner().getWalletAddress());
        }

        return builder.build();
    }
}

