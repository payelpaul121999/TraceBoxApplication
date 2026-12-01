package com.tracebox.inventory.stock;

import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.stock.dto.StockRequestCreateRequest;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import com.tracebox.inventory.qrcode.ItemQrCode;
import com.tracebox.inventory.user.User;
import org.springframework.stereotype.Component;

@Component
public class StockRequestMapper {

    /** item and user must be initialised (the repository queries fetch them). */
    public StockRequestResponse toResponse(StockUpdateRequest r) {
        Item item = r.getItem();
        User user = r.getUser();
        return new StockRequestResponse(
                r.getId(),
                item.getId(),
                item.getItemName(),
                item.getSku(),
                item.getUnit(),
                r.getQrCode() == null ? null : r.getQrCode().getId(),
                user.getId(),
                user.getName(),
                r.getOperation(),
                r.getQuantity(),
                r.getRemarks(),
                r.getStatus(),
                r.getReviewedBy() == null ? null : r.getReviewedBy().getId(),
                r.getReviewedAt(),
                r.getRejectionReason(),
                r.getCreatedAt());
    }

    /** New requests always start as PENDING (entity default). qrCode may be null. */
    public StockUpdateRequest toEntity(StockRequestCreateRequest request, Item item,
                                       ItemQrCode qrCode, User user) {
        String remarks = (request.remarks() == null || request.remarks().isBlank())
                ? null : request.remarks().trim();
        return new StockUpdateRequest(item, qrCode, user, request.operation(), request.quantity(), remarks);
    }
}
