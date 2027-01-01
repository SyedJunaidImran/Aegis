package com.aegis.event.dto;

import com.aegis.user.entity.User;
import lombok.*;

/**
 * Public, safe representation of an event organizer.
 * Excludes sensitive credentials, internal role hashes, and administrative fields.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrganizerSummaryResponse {

    private Long id;
    private String fullName;
    private String email;
    private String walletAddress;

    public static OrganizerSummaryResponse fromEntity(User user) {
        if (user == null) {
            return null;
        }
        return OrganizerSummaryResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .walletAddress(user.getWalletAddress())
                .build();
    }
}

