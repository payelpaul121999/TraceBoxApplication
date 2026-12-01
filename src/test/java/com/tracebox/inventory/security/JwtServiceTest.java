package com.tracebox.inventory.security;

import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.config.JwtProperties;
import com.tracebox.inventory.support.TestData;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static String secret(String seed) {
        return Base64.getEncoder().encodeToString(seed.repeat(48).getBytes(StandardCharsets.UTF_8)).substring(0, 64);
    }

    private final UserPrincipal principal =
            UserPrincipal.of(TestData.user(42L, RoleName.ADMIN, "admin@test.com"));

    @Test
    void generatedToken_roundTripsWithSubjectJtiAndRole() {
        JwtService service = new JwtService(new JwtProperties(secret("a"), 3_600_000, "tracebox"));

        Claims claims = service.parse(service.generateToken(principal));

        assertThat(service.getUserId(claims)).isEqualTo(42L);
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.get("role", String.class)).isEqualTo("ADMIN");
        assertThat(claims.getIssuer()).isEqualTo("tracebox");
    }

    @Test
    void tokenSignedWithAnotherSecret_isRejected() {
        JwtService issuer = new JwtService(new JwtProperties(secret("a"), 3_600_000, "tracebox"));
        JwtService verifier = new JwtService(new JwtProperties(secret("b"), 3_600_000, "tracebox"));

        String token = issuer.generateToken(principal);

        assertThatThrownBy(() -> verifier.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedToken_isRejected() {
        JwtService service = new JwtService(new JwtProperties(secret("a"), 3_600_000, "tracebox"));
        String token = service.generateToken(principal);
        String tampered = token.substring(0, token.length() - 3) + "abc";

        assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_isRejected() throws InterruptedException {
        JwtService service = new JwtService(new JwtProperties(secret("a"), 1, "tracebox"));
        String token = service.generateToken(principal);
        Thread.sleep(50);

        assertThatThrownBy(() -> service.parse(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tokenFromAnotherIssuer_isRejected() {
        JwtService other = new JwtService(new JwtProperties(secret("a"), 3_600_000, "someone-else"));
        JwtService service = new JwtService(new JwtProperties(secret("a"), 3_600_000, "tracebox"));

        assertThatThrownBy(() -> service.parse(other.generateToken(principal))).isInstanceOf(JwtException.class);
    }

    @Test
    void secretShorterThan256Bits_isRefusedAtStartup() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> new JwtService(new JwtProperties(shortSecret, 1000, "tracebox")))
                .isInstanceOf(IllegalStateException.class);
    }
}
