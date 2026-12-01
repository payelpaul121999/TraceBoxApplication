package com.tracebox.inventory.transaction;

import com.tracebox.inventory.transaction.dto.StockTransactionResponse;
import org.springframework.stereotype.Component;

@Component
public class StockTransactionMapper {

    /** item and approvedBy must be initialised (StockTransactionRepository fetches them). */
    public StockTransactionResponse toResponse(StockTransaction t) {
        return new StockTransactionResponse(
                t.getId(),
                t.getItem().getId(),
                t.getItem().getItemName(),
                t.getRequest().getId(),
                t.getTransactionType(),
                t.getQuantity(),
                t.getPreviousQuantity(),
                t.getNewQuantity(),
                t.getApprovedBy().getId(),
                t.getApprovedBy().getName(),
                t.getCreatedAt());
    }
}
