package com.tracebox.inventory.item.dto;

import com.tracebox.inventory.common.util.ValidationPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ItemCreateRequest(
        @NotBlank(message = "Item name is required")
        @Size(max = 150, message = "Item name must be at most 150 characters") String itemName,

        @NotBlank(message = "SKU is required")
        @Size(max = 64, message = "SKU must be at most 64 characters")
        @Pattern(regexp = ValidationPatterns.SKU, message = ValidationPatterns.SKU_MESSAGE) String sku,

        @Size(max = 1000, message = "Description must be at most 1000 characters") String description,

        @NotBlank(message = "Category is required")
        @Size(max = 100, message = "Category must be at most 100 characters") String category,

        @NotBlank(message = "Unit is required")
        @Size(max = 30, message = "Unit must be at most 30 characters") String unit,

        @NotNull(message = "Minimum stock level is required")
        @PositiveOrZero(message = "Minimum stock level cannot be negative") Integer minStockLevel,

        /** Opening balance set by the admin when the item is created (defaults to 0). */
        @PositiveOrZero(message = "Initial quantity cannot be negative")
        @Max(value = 1_000_000, message = "Initial quantity is too large") Integer initialQuantity) {
}
