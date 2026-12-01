package com.tracebox.inventory.inventory.dto;

import java.time.Instant;

/** Used by both GET /user/inventory/{itemId} and the admin inventory listings. */
public record InventoryResponse(
        Long itemId,
        String itemName,
        String sku,
        String category,
        String unit,
        int availableQuantity,
        int minStockLevel,
        boolean lowStock,
        Instant updatedAt) {
}
