package com.tracebox.inventory.item.dto;

import java.time.Instant;

/** availableQuantity is null when the caller did not load inventory (e.g. right after an update). */
public record ItemResponse(
        Long id,
        String itemName,
        String sku,
        String description,
        String category,
        String unit,
        int minStockLevel,
        boolean active,
        Integer availableQuantity,
        Long createdById,
        Instant createdAt,
        Instant updatedAt) {
}
