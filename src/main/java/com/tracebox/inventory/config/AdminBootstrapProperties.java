package com.tracebox.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from app.admin-bootstrap.* (ADMIN_* environment variables). */
@ConfigurationProperties(prefix = "app.admin-bootstrap")
public record AdminBootstrapProperties(
        boolean enabled,
        String name,
        String email,
        String password) {
}
