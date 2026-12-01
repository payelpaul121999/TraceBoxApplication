package com.tracebox.inventory.approval.dto;

import com.tracebox.inventory.stock.dto.StockRequestResponse;

/**
 * Everything an admin needs to decide: the request, the item's CURRENT stock, and (once decided)
 * the recorded decision. decision is null while the request is still pending.
 */
public record ApprovalDetailResponse(
        StockRequestResponse request,
        int currentStock,
        ApprovalHistoryResponse decision) {
}
