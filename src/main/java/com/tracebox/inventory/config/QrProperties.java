package com.tracebox.inventory.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Bound from app.qr.* */
@Validated
@ConfigurationProperties(prefix = "app.qr")
public record QrProperties(
        @NotBlank String tokenPrefix,
        @Min(100) @Max(1000) int imageSize) {
}
