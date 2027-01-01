package com.aegis.resale.dto;

import com.aegis.resale.entity.ResaleListing;
import com.aegis.resale.entity.ResaleStatus;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * Public response DTO for an official resale listing.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResaleListingResponse {

    private Long id;
    private Long ticketId;
    private Long tokenId;
    private BigInteger resalePrice;
    private BigInteger originalFaceValue;
    private ResaleStatus status;
    private String reservedBuyerWallet;
    private Instant reservedUntil;
    private Boolean isReserved;
    private Boolean onChainReservationConfirmed;
    private Boolean isPendingReassignment;
    private Instant listedAt;
    private Instant soldAt;

    // Associated event summary
    private Long eventId;
    private String eventTitle;
    private String eventVenue;
    private Instant eventDate;

    // Associated seller summary
    private Long sellerId;
    private String sellerName;
    private String sellerWalletAddress;

    // Associated buyer summary (if sold)
    private Long buyerId;
    private String buyerName;
    private String buyerWalletAddress;

    public static ResaleListingResponse fromEntity(ResaleListing listing) {
        if (listing == null) {
            return null;
        }

        Instant now = Instant.now();
        boolean isCurrentlyReserved = listing.getReservedUntil() != null && now.isBefore(listing.getReservedUntil());
        boolean isPendingReassignment = listing.getStatus() == ResaleStatus.RESERVED &&
                (listing.getReservedUntil() == null || !now.isBefore(listing.getReservedUntil()) || !Boolean.TRUE.equals(listing.getOnChainReservationConfirmed()));

        ResaleListingResponseBuilder builder = ResaleListingResponse.builder()
                .id(listing.getId())
                .resalePrice(listing.getResalePrice())
                .status(listing.getStatus())
                .reservedUntil(listing.getReservedUntil())
                .isReserved(isCurrentlyReserved && Boolean.TRUE.equals(listing.getOnChainReservationConfirmed()))
                .onChainReservationConfirmed(Boolean.TRUE.equals(listing.getOnChainReservationConfirmed()))
                .isPendingReassignment(isPendingReassignment)
                .listedAt(listing.getListedAt())
                .soldAt(listing.getSoldAt());

        if (listing.getTicket() != null) {
            builder.ticketId(listing.getTicket().getId())
                    .tokenId(listing.getTicket().getTokenId());

            if (listing.getTicket().getEvent() != null) {
                builder.eventId(listing.getTicket().getEvent().getId())
                        .eventTitle(listing.getTicket().getEvent().getTitle())
                        .eventVenue(listing.getTicket().getEvent().getVenue())
                        .eventDate(listing.getTicket().getEvent().getEventDate())
                        .originalFaceValue(listing.getTicket().getEvent().getTicketPrice());
            }
        }

        if (listing.getSeller() != null) {
            builder.sellerId(listing.getSeller().getId())
                    .sellerName(listing.getSeller().getFullName())
                    .sellerWalletAddress(listing.getSeller().getWalletAddress());
        }

        if (listing.getReservedBuyer() != null) {
            builder.reservedBuyerWallet(listing.getReservedBuyer().getWalletAddress());
        }

        if (listing.getBuyer() != null) {
            builder.buyerId(listing.getBuyer().getId())
                    .buyerName(listing.getBuyer().getFullName())
                    .buyerWalletAddress(listing.getBuyer().getWalletAddress());
        }

        return builder.build();
    }
}

