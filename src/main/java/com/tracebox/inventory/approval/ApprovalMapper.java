package com.tracebox.inventory.approval;

import com.tracebox.inventory.approval.dto.ApprovalHistoryResponse;
import com.tracebox.inventory.stock.StockUpdateRequest;
import org.springframework.stereotype.Component;

@Component
public class ApprovalMapper {

    /** request and admin must be initialised (ApprovalHistoryRepository fetches them). */
    public ApprovalHistoryResponse toResponse(ApprovalHistory h) {
        StockUpdateRequest request = h.getRequest();
        return new ApprovalHistoryResponse(
                h.getId(),
                request.getId(),
                request.getOperation(),
                request.getQuantity(),
                h.getAdmin().getId(),
                h.getAdmin().getName(),
                h.getAction(),
                h.getComments(),
                h.getCreatedAt());
    }
}
