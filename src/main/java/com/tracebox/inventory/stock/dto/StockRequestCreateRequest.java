package com.tracebox.inventory.stock.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.common.util.ValidationPatterns;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The item is identified by either the scanned qrToken (preferred, used by the Android app)
 * or an itemId. If both are sent, the service verifies that they refer to the same item.
 */
public record StockRequestCreateRequest(
        Long itemId,

        @Size(max = 64, message = "QR token is too long")
        @Pattern(regexp = ValidationPatterns.QR_TOKEN, message = ValidationPatterns.QR_TOKEN_MESSAGE) String qrToken,

        @NotNull(message = "Operation is required (STOCK_IN or STOCK_OUT)") StockOperation operation,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be greater than zero")
        @Max(value = 1_000_000, message = "Quantity is too large") Integer quantity,

        @Size(max = 500, message = "Remarks must be at most 500 characters") String remarks) {

    @JsonIgnore
    @AssertTrue(message = "Either itemId or qrToken must be provided")
    public boolean isItemIdentified() {
        return itemId != null || (qrToken != null && !qrToken.isBlank());
    }
}
