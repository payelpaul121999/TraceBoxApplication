package com.tracebox.inventory.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAndSecurityIT extends AbstractIntegrationTest {

    @Test
    void bootstrapAdminCanLogin_andResponseNeverContainsAPassword() throws Exception {
        MvcResult result = call(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.user.password").doesNotExist())
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("$2a$");
    }

    @Test
    void wrongPasswordAndUnknownEmail_getTheSame401() throws Exception {
        call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", ADMIN_EMAIL, "password", "Wrong#12345"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", unique("ghost") + "@test.com", "password", "Wrong#12345"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void register_alwaysCreatesAUser_evenIfAdminRoleIsRequested() throws Exception {
        String email = unique("sneaky-") + "@test.com";
        call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of(
                "name", "Sneaky", "email", email, "password", USER_PASSWORD, "role", "ADMIN", "roleName", "ADMIN"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("USER"));

        String token = login(email, USER_PASSWORD);
        call(HttpMethod.GET, "/api/v1/admin/items", token, null).andExpect(status().isForbidden());
    }

    @Test
    void register_rejectsDuplicateEmailWeakPasswordAndBadEmail() throws Exception {
        TestUser existing = registerUser();

        call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of(
                "name", "Dup", "email", existing.email().toUpperCase(), "password", USER_PASSWORD))
                .andExpect(status().isConflict());
        call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of(
                "name", "Weak", "email", unique("weak-") + "@test.com", "password", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.password").exists());
        call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of(
                "name", "Bad", "email", "not-an-email", "password", USER_PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").exists());
    }

    @Test
    void protectedEndpoints_requireAValidToken() throws Exception {
        call(HttpMethod.GET, "/api/v1/profile", null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        call(HttpMethod.GET, "/api/v1/profile", "garbage.token.value", null).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, "/api/v1/admin/items", null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void roleBasedAuthorization_isEnforcedInBothDirections() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();

        call(HttpMethod.GET, "/api/v1/admin/items", user.token(), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        call(HttpMethod.GET, "/api/v1/admin/approvals/pending", user.token(), null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/v1/admin/inventory", user.token(), null).andExpect(status().isForbidden());

        call(HttpMethod.GET, "/api/v1/user/stock-requests", admin, null).andExpect(status().isForbidden());
        call(HttpMethod.POST, "/api/v1/user/qr/validate", admin, Map.of("qrToken", "QR-ABCDEF")).andExpect(status().isForbidden());

        call(HttpMethod.GET, "/api/v1/admin/items", admin, null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/user/stock-requests", user.token(), null).andExpect(status().isOk());
        // profile is open to both roles
        call(HttpMethod.GET, "/api/v1/profile", admin, null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/profile", user.token(), null).andExpect(status().isOk());
    }

    @Test
    void logout_revokesTheTokenImmediately() throws Exception {
        TestUser user = registerUser();
        call(HttpMethod.GET, "/api/v1/profile", user.token(), null).andExpect(status().isOk());

        call(HttpMethod.POST, "/api/v1/auth/logout", user.token(), null).andExpect(status().isOk());

        call(HttpMethod.GET, "/api/v1/profile", user.token(), null).andExpect(status().isUnauthorized());
        // logging in again still works
        String fresh = login(user.email(), USER_PASSWORD);
        call(HttpMethod.GET, "/api/v1/profile", fresh, null).andExpect(status().isOk());
    }

    @Test
    void changePassword_invalidatesOldTokens_andReturnsAWorkingNewOne() throws Exception {
        TestUser user = registerUser();
        Thread.sleep(1100);   // JWT iat has 1-second resolution; make sure the old token predates the change

        MvcResult result = call(HttpMethod.POST, "/api/v1/profile/change-password", user.token(),
                Map.of("currentPassword", USER_PASSWORD, "newPassword", "NewPassw0rd#2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andReturn();
        String newToken = read(result, "$.data.accessToken");

        call(HttpMethod.GET, "/api/v1/profile", user.token(), null).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, "/api/v1/profile", newToken, null).andExpect(status().isOk());

        call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", user.email(), "password", USER_PASSWORD))
                .andExpect(status().isUnauthorized());
        call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", user.email(), "password", "NewPassw0rd#2"))
                .andExpect(status().isOk());
    }

    @Test
    void changePassword_requiresTheCorrectCurrentPassword() throws Exception {
        TestUser user = registerUser();

        call(HttpMethod.POST, "/api/v1/auth/change-password", user.token(),
                Map.of("currentPassword", "Wrong#12345", "newPassword", "NewPassw0rd#2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Current password is incorrect")));
        call(HttpMethod.GET, "/api/v1/profile", user.token(), null).andExpect(status().isOk());
    }

    @Test
    void repeatedFailedLogins_getLockedOutWith429AndRetryAfter() throws Exception {
        String email = unique("brute-") + "@test.com";
        for (int i = 0; i < 5; i++) {
            call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", email, "password", "Wrong#12345"))
                    .andExpect(status().isUnauthorized());
        }
        call(HttpMethod.POST, "/api/v1/auth/login", null, Map.of("email", email, "password", "Wrong#12345"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void profile_canBeReadAndUpdated_withoutExposingThePasswordHash() throws Exception {
        TestUser user = registerUser();

        call(HttpMethod.PUT, "/api/v1/profile", user.token(), Map.of(
                "name", "Renamed User", "phone", "+919876543210", "profileImage", "https://example.com/me.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed User"))
                .andExpect(jsonPath("$.data.phone").value("+919876543210"));

        MvcResult result = call(HttpMethod.GET, "/api/v1/profile", user.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(user.email()))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("$2a$");

        call(HttpMethod.PUT, "/api/v1/profile", user.token(), Map.of("name", "X", "phone", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.phone").exists());
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        call(HttpMethod.GET, "/api/v1/profile", null, null)
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("X-Frame-Options", not("")));
    }
}
