package com.tracebox.inventory.stock.dto;

import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.enums.StockOperation;

import java.time.Instant;

public record StockRequestResponse(
        Long id,
        Long itemId,
        String itemName,
        String sku,
        String unit,
        Long qrCodeId,
        Long userId,
        String userName,
        StockOperation operation,
        int quantity,
        String remarks,
        RequestStatus status,
        Long reviewedById,
        Instant reviewedAt,
        String rejectionReason,
        Instant createdAt) {
}
