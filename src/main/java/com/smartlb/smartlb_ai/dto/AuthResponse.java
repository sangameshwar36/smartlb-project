package com.smartlb.smartlb_ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response body returned after a successful login.
 *
 * <p>Contains the signed JWT access token and user metadata. The token type is always "Bearer".
 * Password is never included.
 */
public record AuthResponse(
    String accessToken,
    String tokenType,
    long expiresInMs,
    UserResponse user
) {
    public AuthResponse(String accessToken, long expiresInMs) {
        this(accessToken, "Bearer", expiresInMs, null);
    }

    public AuthResponse(String accessToken, long expiresInMs, UserResponse user) {
        this(accessToken, "Bearer", expiresInMs, user);
    }

    /**
     * Alias for frontend clients expecting "token" rather than "accessToken".
     */
    @JsonProperty("token")
    public String token() {
        return accessToken;
    }
}
