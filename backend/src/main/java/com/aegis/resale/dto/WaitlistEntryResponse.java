package com.aegis.resale.dto;

import com.aegis.resale.entity.WaitlistEntry;
import com.aegis.resale.entity.WaitlistStatus;
import lombok.*;

import java.time.Instant;

/**
 * Public response DTO for user's FIFO waitlist status and queue position.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaitlistEntryResponse {

    private Long id;
    private Long eventId;
    private String eventTitle;
    private Long userId;
    private Integer position;
    private Integer queueAhead;
    private WaitlistStatus status;
    private Instant joinedAt;
    private Instant notifiedAt;
    private Instant expiresAt;
    private Long offeredListingId;

    public static WaitlistEntryResponse fromEntity(WaitlistEntry entry, int queueAhead, Long offeredListingId) {
        if (entry == null) {
            return null;
        }

        WaitlistEntryResponseBuilder builder = WaitlistEntryResponse.builder()
                .id(entry.getId())
                .position(entry.getPosition())
                .queueAhead(queueAhead)
                .status(entry.getStatus())
                .joinedAt(entry.getJoinedAt())
                .notifiedAt(entry.getNotifiedAt())
                .expiresAt(entry.getExpiresAt())
                .offeredListingId(offeredListingId);

        if (entry.getEvent() != null) {
            builder.eventId(entry.getEvent().getId())
                    .eventTitle(entry.getEvent().getTitle());
        }

        if (entry.getUser() != null) {
            builder.userId(entry.getUser().getId());
        }

        return builder.build();
    }
}

