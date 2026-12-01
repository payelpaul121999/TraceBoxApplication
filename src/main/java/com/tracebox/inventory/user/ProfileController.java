package com.tracebox.inventory.user;

import com.tracebox.inventory.auth.dto.AuthResponse;
import com.tracebox.inventory.auth.dto.ChangePasswordRequest;
import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.user.dto.UpdateProfileRequest;
import com.tracebox.inventory.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profile")
@PreAuthorize("isAuthenticated()")
@Tag(name = "Profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ApiResponse<UserResponse> get(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(profileService.getProfile(principal.getId()));
    }

    @PutMapping
    public ApiResponse<UserResponse> update(@AuthenticationPrincipal UserPrincipal principal,
                                            @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok("Profile updated", profileService.updateProfile(principal.getId(), request));
    }

    @PostMapping("/change-password")
    public ApiResponse<AuthResponse> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                                    @Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.ok("Password changed successfully",
                profileService.changePassword(principal.getId(), request));
    }
}
