package com.tracebox.inventory.user;

import com.tracebox.inventory.auth.dto.RegisterRequest;
import com.tracebox.inventory.role.Role;
import com.tracebox.inventory.user.dto.UpdateProfileRequest;
import com.tracebox.inventory.user.dto.UserResponse;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    /** The role must be initialised (fetched via entity graph or inside a transaction). */
    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getProfileImage(),
                user.getRole().getRoleName().name(),
                user.isActive(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }

    /** The password must already be BCrypt-encoded by the caller. */
    public User toEntity(RegisterRequest request, Role role, String encodedPassword) {
        User user = new User(role, request.name().trim(), request.email().trim().toLowerCase(), encodedPassword);
        user.setPhone(blankToNull(request.phone()));
        return user;
    }

    public void applyProfileUpdate(User user, UpdateProfileRequest request) {
        user.setName(request.name().trim());
        user.setPhone(blankToNull(request.phone()));
        user.setProfileImage(blankToNull(request.profileImage()));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
