package com.tracebox.inventory.transaction.dto;

import com.tracebox.inventory.common.enums.StockOperation;

import java.time.Instant;

public record StockTransactionResponse(
        Long id,
        Long itemId,
        String itemName,
        Long requestId,
        StockOperation transactionType,
        int quantity,
        int previousQuantity,
        int newQuantity,
        Long approvedById,
        String approvedByName,
        Instant createdAt) {
}
