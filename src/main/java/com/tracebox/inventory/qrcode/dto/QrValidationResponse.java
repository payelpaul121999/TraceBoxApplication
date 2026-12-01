package com.tracebox.inventory.qrcode.dto;

import com.tracebox.inventory.common.enums.QrStatus;

/**
 * Returned to the Android app after a successful scan. Invalid or deactivated tokens never
 * produce this object; they raise InvalidQrCodeException instead.
 */
public record QrValidationResponse(
        String qrToken,
        QrStatus qrStatus,
        Long itemId,
        String itemName,
        String sku,
        String description,
        String category,
        String unit,
        int availableQuantity) {
}
