package com.tracebox.inventory.auth;

import com.tracebox.inventory.auth.dto.AuthResponse;
import com.tracebox.inventory.auth.dto.ChangePasswordRequest;
import com.tracebox.inventory.auth.dto.LoginRequest;
import com.tracebox.inventory.auth.dto.RegisterRequest;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.TooManyLoginAttemptsException;
import com.tracebox.inventory.role.RoleRepository;
import com.tracebox.inventory.security.JwtService;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.support.TestData;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserMapper;
import com.tracebox.inventory.user.UserRepository;
import com.tracebox.inventory.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock AuthenticationManager authenticationManager;
    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock RevokedTokenRepository revokedTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock LoginAttemptService loginAttemptService;

    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(authenticationManager, userRepository, roleRepository,
                revokedTokenRepository, passwordEncoder, jwtService, new UserMapper(), loginAttemptService);
    }

    // ---------------------------------------------------------------- register

    @Test
    void register_createsUserRoleWithEncodedPassword() {
        when(userRepository.existsByEmailIgnoreCase("new@test.com")).thenReturn(false);
        when(roleRepository.findByRoleName(RoleName.USER)).thenReturn(Optional.of(TestData.role(RoleName.USER)));
        when(passwordEncoder.encode("Passw0rd1")).thenReturn("ENCODED");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = service.register(new RegisterRequest("New User", "  New@Test.com ", "Passw0rd1", null));

        assertThat(response.role()).isEqualTo("USER");
        assertThat(response.email()).isEqualTo("new@test.com");
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("ENCODED");
    }

    @Test
    void register_rejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("dup@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Dup", "dup@test.com", "Passw0rd1", null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- login

    @Test
    void login_success_returnsTokenAndClearsFailureCounter() {
        User user = TestData.user(1L, RoleName.USER, "u@test.com");
        UserPrincipal principal = UserPrincipal.of(user);
        when(authenticationManager.authenticate(any())).thenReturn(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(jwtService.generateToken(principal)).thenReturn("jwt");
        when(jwtService.getExpiresInSeconds()).thenReturn(3600L);

        AuthResponse response = service.login(new LoginRequest("u@test.com", "Passw0rd1"), "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().role()).isEqualTo("USER");
        verify(loginAttemptService).recordSuccess(LoginAttemptService.key("u@test.com", "1.2.3.4"));
    }

    @Test
    void login_badCredentials_recordsFailureAndRethrows() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> service.login(new LoginRequest("a@b.com", "wrong"), "1.2.3.4"))
                .isInstanceOf(BadCredentialsException.class);

        verify(loginAttemptService).recordFailure(LoginAttemptService.key("a@b.com", "1.2.3.4"));
        verify(loginAttemptService, never()).recordSuccess(anyString());
    }

    @Test
    void login_lockedKey_neverReachesAuthentication() {
        doThrow(new TooManyLoginAttemptsException(30)).when(loginAttemptService).assertNotLocked(anyString());

        assertThatThrownBy(() -> service.login(new LoginRequest("a@b.com", "x"), "1.2.3.4"))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        verifyNoInteractions(authenticationManager);
    }

    // ---------------------------------------------------------------- change password

    @Test
    void changePassword_wrongCurrentPassword_isRejected() {
        User user = TestData.user(1L, RoleName.USER, "u@test.com");
        when(userRepository.findWithRoleById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("bad", "HASH")).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(1L, new ChangePasswordRequest("bad", "NewPass12")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Current password is incorrect");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void changePassword_sameAsCurrent_isRejected() {
        User user = TestData.user(1L, RoleName.USER, "u@test.com");
        when(userRepository.findWithRoleById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), eq("HASH"))).thenReturn(true);

        assertThatThrownBy(() -> service.changePassword(1L, new ChangePasswordRequest("OldPass12", "OldPass12")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("different");
    }

    @Test
    void changePassword_success_storesHashStampsTimeAndIssuesNewToken() {
        User user = TestData.user(1L, RoleName.USER, "u@test.com");
        when(userRepository.findWithRoleById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass12", "HASH")).thenReturn(true);
        when(passwordEncoder.matches("NewPass12", "HASH")).thenReturn(false);
        when(passwordEncoder.encode("NewPass12")).thenReturn("NEW_HASH");
        when(userRepository.saveAndFlush(user)).thenReturn(user);
        when(jwtService.generateToken(any(UserPrincipal.class))).thenReturn("new-jwt");
        when(jwtService.getExpiresInSeconds()).thenReturn(3600L);

        AuthResponse response = service.changePassword(1L, new ChangePasswordRequest("OldPass12", "NewPass12"));

        assertThat(user.getPassword()).isEqualTo("NEW_HASH");
        assertThat(user.getPasswordChangedAt()).isNotNull();
        assertThat(response.accessToken()).isEqualTo("new-jwt");
    }
}
