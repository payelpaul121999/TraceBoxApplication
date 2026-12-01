package com.tracebox.inventory.auth;

import com.tracebox.inventory.auth.dto.AuthResponse;
import com.tracebox.inventory.auth.dto.ChangePasswordRequest;
import com.tracebox.inventory.auth.dto.LoginRequest;
import com.tracebox.inventory.auth.dto.RegisterRequest;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.role.Role;
import com.tracebox.inventory.role.RoleRepository;
import com.tracebox.inventory.security.JwtService;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserMapper;
import com.tracebox.inventory.user.UserRepository;
import com.tracebox.inventory.user.dto.UserResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final LoginAttemptService loginAttemptService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       RoleRepository roleRepository,
                       RevokedTokenRepository revokedTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       UserMapper userMapper,
                       LoginAttemptService loginAttemptService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.loginAttemptService = loginAttemptService;
    }

    /**
     * Wrong password / unknown email -> BadCredentialsException (401, same message for both) and
     * counts towards the lockout. Locked key -> TooManyLoginAttemptsException (429).
     * Deactivated account -> DisabledException (403).
     */
    public AuthResponse login(LoginRequest request, String clientIp) {
        String key = LoginAttemptService.key(request.email(), clientIp);
        loginAttemptService.assertNotLocked(key);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email().trim(), request.password()));
        } catch (BadCredentialsException e) {
            loginAttemptService.recordFailure(key);
            throw e;
        }
        loginAttemptService.recordSuccess(key);

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        return AuthResponse.bearer(jwtService.generateToken(principal), jwtService.getExpiresInSeconds(),
                userMapper.toResponse(principal.getUser()));
    }

    /** Public registration always creates a USER; the role cannot be chosen by the caller. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email is already registered");
        }
        Role userRole = roleRepository.findByRoleName(RoleName.USER)
                .orElseThrow(() -> new IllegalStateException("USER role missing: Flyway seed did not run"));
        User saved = userRepository.save(
                userMapper.toEntity(request, userRole, passwordEncoder.encode(request.password())));
        return userMapper.toResponse(saved);
    }

    /** Idempotent. Stores the token's jti until its natural expiry; the filter rejects it from then on. */
    @Transactional
    public void logout(String token) {
        Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidRequestException("Invalid token");
        }
        String jti = claims.getId();
        if (jti != null && !revokedTokenRepository.existsById(jti)) {
            revokedTokenRepository.save(new RevokedToken(jti, claims.getExpiration().toInstant()));
        }
    }

    /**
     * Shared by /auth/change-password and /profile/change-password.
     * Stamps passwordChangedAt, which makes the JWT filter reject EVERY token issued earlier
     * (stolen or forgotten sessions die), and returns a fresh token so the caller stays logged in.
     */
    @Transactional
    public AuthResponse changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findWithRoleById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", userId));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new InvalidRequestException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new InvalidRequestException("New password must be different from the current password");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        User saved = userRepository.saveAndFlush(user);

        String token = jwtService.generateToken(UserPrincipal.of(saved));
        return AuthResponse.bearer(token, jwtService.getExpiresInSeconds(), userMapper.toResponse(saved));
    }
}
