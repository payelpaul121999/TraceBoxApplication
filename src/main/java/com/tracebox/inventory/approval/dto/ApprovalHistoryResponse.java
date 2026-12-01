package com.tracebox.inventory.approval.dto;

import com.tracebox.inventory.common.enums.ApprovalAction;
import com.tracebox.inventory.common.enums.StockOperation;

import java.time.Instant;

public record ApprovalHistoryResponse(
        Long id,
        Long requestId,
        StockOperation operation,
        int quantity,
        Long adminId,
        String adminName,
        ApprovalAction action,
        String comments,
        Instant createdAt) {
}
