package com.aegis.auth.dto;

import com.aegis.user.entity.Role;
import lombok.*;

import java.time.Instant;

/**
 * Safe user profile response DTO.
 * Never exposes password hash or sensitive internal entity state.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserResponse {

    private Long id;
    private String email;
    private String fullName;
    private Role role;
    private String walletAddress;
    private Instant walletLinkedAt;
    private Instant createdAt;

    public static UserResponse fromEntity(com.aegis.user.entity.User user) {
        if (user == null) {
            return null;
        }
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .walletAddress(user.getWalletAddress())
                .walletLinkedAt(user.getWalletLinkedAt())
                .createdAt(user.getCreatedAt())
                .build();
    }
}

