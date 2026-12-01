package com.tracebox.inventory.qrcode.dto;

import com.tracebox.inventory.common.enums.QrStatus;

import java.time.Instant;

/** Admin-facing QR record. */
public record QrCodeResponse(
        Long id,
        Long itemId,
        String qrToken,
        String qrImageUrl,
        QrStatus status,
        Instant createdAt) {
}
