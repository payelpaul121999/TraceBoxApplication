package com.tracebox.inventory.auth;

import com.tracebox.inventory.auth.dto.AuthResponse;
import com.tracebox.inventory.auth.dto.ChangePasswordRequest;
import com.tracebox.inventory.auth.dto.LoginRequest;
import com.tracebox.inventory.auth.dto.RegisterRequest;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.security.JwtAuthenticationFilter;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * The client IP comes from getRemoteAddr(). Behind a reverse proxy set
     * FORWARD_HEADERS_STRATEGY=native so it reflects the real client address.
     */
    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                           HttpServletRequest httpRequest) {
        return ApiResponse.ok("Login successful", authService.login(request, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful", authService.register(request)));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        String token = JwtAuthenticationFilter.extractToken(request);
        if (token == null) {
            throw new InvalidRequestException("Authorization header with a Bearer token is required");
        }
        authService.logout(token);
        return ApiResponse.message("Logged out successfully");
    }

    /** All previously issued tokens stop working; the response carries a new token for this session. */
    @PostMapping("/change-password")
    public ApiResponse<AuthResponse> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                                    @Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.ok("Password changed successfully", authService.changePassword(principal.getId(), request));
    }
}
