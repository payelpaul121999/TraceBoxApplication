package com.tracebox.inventory.user.dto;

import java.time.Instant;

/** Public view of an account. The password hash is never part of any response. */
public record UserResponse(
        Long id,
        String name,
        String email,
        String phone,
        String profileImage,
        String role,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
