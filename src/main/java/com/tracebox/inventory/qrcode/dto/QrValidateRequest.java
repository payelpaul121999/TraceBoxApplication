package com.tracebox.inventory.qrcode.dto;

import com.tracebox.inventory.common.util.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record QrValidateRequest(
        @NotBlank(message = "QR token is required")
        @Size(max = 64, message = "QR token is too long")
        @Pattern(regexp = ValidationPatterns.QR_TOKEN, message = ValidationPatterns.QR_TOKEN_MESSAGE) String qrToken) {
}
