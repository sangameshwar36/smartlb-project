package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.Role;

import java.time.Instant;

/**
 * Safe response object returned after successful registration or profile queries.
 *
 * <p>Password hash is explicitly excluded.
 */
public record UserResponse(
    Long id,
    String fullName,
    String email,
    Role role,
    boolean enabled,
    Instant createdAt
) {}
