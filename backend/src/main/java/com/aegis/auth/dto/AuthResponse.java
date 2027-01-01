package com.aegis.auth.dto;

import lombok.*;

/**
 * Authentication response DTO containing signed JWT and safe user profile.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponse {

    private String token;

    @Builder.Default
    private String tokenType = "Bearer";

    private Long expiresInMs;

    private UserResponse user;
}

