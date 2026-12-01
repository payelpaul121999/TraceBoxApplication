package com.tracebox.inventory.item;

import com.tracebox.inventory.item.dto.ItemCreateRequest;
import com.tracebox.inventory.item.dto.ItemResponse;
import com.tracebox.inventory.item.dto.ItemUpdateRequest;
import com.tracebox.inventory.user.User;
import org.springframework.stereotype.Component;

@Component
public class ItemMapper {

    public ItemResponse toResponse(Item item, Integer availableQuantity) {
        return new ItemResponse(
                item.getId(),
                item.getItemName(),
                item.getSku(),
                item.getDescription(),
                item.getCategory(),
                item.getUnit(),
                item.getMinStockLevel(),
                item.isActive(),
                availableQuantity,
                // getId() on a lazy proxy does not trigger a query, so no N+1 here
                item.getCreatedBy().getId(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    public ItemResponse toResponse(Item item) {
        return toResponse(item, null);
    }

    public Item toEntity(ItemCreateRequest request, User createdBy) {
        return new Item(
                request.itemName().trim(),
                normalizeSku(request.sku()),
                blankToNull(request.description()),
                request.category().trim(),
                request.unit().trim(),
                request.minStockLevel(),
                createdBy);
    }

    public void applyUpdate(Item item, ItemUpdateRequest request) {
        item.setItemName(request.itemName().trim());
        item.setSku(normalizeSku(request.sku()));
        item.setDescription(blankToNull(request.description()));
        item.setCategory(request.category().trim());
        item.setUnit(request.unit().trim());
        item.setMinStockLevel(request.minStockLevel());
        if (request.active() != null) {
            item.setActive(request.active());
        }
    }

    /** SKUs are stored upper-case so uniqueness is effectively case-insensitive. */
    public static String normalizeSku(String sku) {
        return sku.trim().toUpperCase();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
