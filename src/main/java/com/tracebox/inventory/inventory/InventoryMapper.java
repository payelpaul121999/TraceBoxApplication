package com.tracebox.inventory.inventory;

import com.tracebox.inventory.inventory.dto.InventoryResponse;
import com.tracebox.inventory.item.Item;
import org.springframework.stereotype.Component;

@Component
public class InventoryMapper {

    /** Inventory.item must be initialised (the repository queries fetch it). */
    public InventoryResponse toResponse(Inventory inventory) {
        Item item = inventory.getItem();
        return new InventoryResponse(
                item.getId(),
                item.getItemName(),
                item.getSku(),
                item.getCategory(),
                item.getUnit(),
                inventory.getAvailableQuantity(),
                item.getMinStockLevel(),
                inventory.getAvailableQuantity() <= item.getMinStockLevel(),
                inventory.getUpdatedAt());
    }
}
