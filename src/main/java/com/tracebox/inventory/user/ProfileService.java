package com.tracebox.inventory.user;

import com.tracebox.inventory.auth.AuthService;
import com.tracebox.inventory.auth.dto.AuthResponse;
import com.tracebox.inventory.auth.dto.ChangePasswordRequest;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.user.dto.UpdateProfileRequest;
import com.tracebox.inventory.user.dto.UserResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service profile for both ADMIN and USER accounts. Every method works on the id of the
 * authenticated caller, so one account can never read or change another one's profile.
 * Email and role are deliberately not editable here.
 */
@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final AuthService authService;

    public ProfileService(UserRepository userRepository, UserMapper userMapper, AuthService authService) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.authService = authService;
    }

    /** Profile and account details (role, active flag, created/updated timestamps). */
    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return userMapper.toResponse(load(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = load(userId);
        userMapper.applyProfileUpdate(user, request);
        // flush so the refreshed updatedAt is part of the response
        return userMapper.toResponse(userRepository.saveAndFlush(user));
    }

    /** Same rules as /auth/change-password; returns a fresh token because older ones are invalidated. */
    public AuthResponse changePassword(Long userId, ChangePasswordRequest request) {
        return authService.changePassword(userId, request);
    }

    private User load(Long userId) {
        return userRepository.findWithRoleById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", userId));
    }
}
