package com.tracebox.inventory.security;

import com.tracebox.inventory.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Creates and verifies signed JWT access tokens.
 * Token layout: sub = user id, jti = random id (used for logout revocation), iss, iat, exp,
 * plus informational email/role claims. Authorities are NOT read from the token; they are
 * reloaded from the database on every request so role/active changes apply immediately.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;   // 256 bit

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        byte[] secretBytes;
        try {
            secretBytes = Decoders.BASE64.decode(properties.secret());
        } catch (RuntimeException e) {
            throw new IllegalStateException("JWT_SECRET must be a valid Base64 string "
                    + "(generate one with: openssl rand -base64 48)", e);
        }
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes (256 bits)");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);
    }

    public String generateToken(UserPrincipal principal) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(properties.expirationMs());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(String.valueOf(principal.getId()))
                .claim("email", principal.getUsername())
                .claim("role", principal.getRoleName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key)
                .compact();
    }

    /**
     * Verifies signature, issuer and expiry.
     * @throws io.jsonwebtoken.JwtException if the token is invalid or expired
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Long getUserId(Claims claims) {
        return Long.parseLong(claims.getSubject());
    }

    public long getExpiresInSeconds() {
        return properties.expirationMs() / 1000;
    }
}
