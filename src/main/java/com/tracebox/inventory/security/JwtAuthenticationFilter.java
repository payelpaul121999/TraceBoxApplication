package com.tracebox.inventory.security;

import com.tracebox.inventory.auth.RevokedTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Reads "Authorization: Bearer <jwt>", validates it, rejects revoked or deactivated cases and,
 * if everything is fine, populates the SecurityContext. It never writes an error itself:
 * when authentication is missing, Spring Security's entry point answers 401.
 * Instantiated in SecurityConfig (not a @Component) so it is not registered twice.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserDetailsServiceImpl userDetailsService;
    private final RevokedTokenRepository revokedTokenRepository;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   UserDetailsServiceImpl userDetailsService,
                                   RevokedTokenRepository revokedTokenRepository) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.revokedTokenRepository = revokedTokenRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = extractToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtService.parse(token);
                String jti = claims.getId();
                if (jti != null && !revokedTokenRepository.existsById(jti)) {
                    UserPrincipal principal = userDetailsService.loadUserById(jwtService.getUserId(claims));
                    if (principal.isEnabled() && !issuedBeforePasswordChange(claims, principal)) {
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {
                // Invalid, expired, malformed or orphaned token: stay unauthenticated -> 401
                log.debug("JWT rejected: {}", e.getMessage());
            }
        }
        chain.doFilter(request, response);
    }

    /** Tokens issued before the latest password change are no longer accepted. */
    private static boolean issuedBeforePasswordChange(Claims claims, UserPrincipal principal) {
        Instant changedAt = principal.getUser().getPasswordChangedAt();
        return changedAt != null
                && claims.getIssuedAt() != null
                && claims.getIssuedAt().toInstant().isBefore(changedAt.truncatedTo(ChronoUnit.SECONDS));
    }

    /** Returns the raw token from the Authorization header, or null if absent/not a Bearer header. */
    public static String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }
}
