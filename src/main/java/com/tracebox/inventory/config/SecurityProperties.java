package com.tracebox.inventory.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Bound from app.security.* (login brute-force protection). */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
        @DefaultValue("5") @Min(1) int loginMaxAttempts,
        @DefaultValue("15") @Min(1) int loginLockMinutes) {
}
