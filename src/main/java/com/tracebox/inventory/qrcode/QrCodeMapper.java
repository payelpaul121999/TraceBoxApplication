package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.qrcode.dto.QrCodeResponse;
import com.tracebox.inventory.qrcode.dto.QrValidationResponse;
import org.springframework.stereotype.Component;

@Component
public class QrCodeMapper {

    public QrCodeResponse toResponse(ItemQrCode qr) {
        return new QrCodeResponse(
                qr.getId(),
                qr.getItem().getId(),
                qr.getQrToken(),
                qr.getQrImageUrl(),
                qr.getStatus(),
                qr.getCreatedAt());
    }

    /** The QR code's item must be initialised (ItemQrCodeRepository.findByQrToken fetches it). */
    public QrValidationResponse toValidationResponse(ItemQrCode qr, int availableQuantity) {
        Item item = qr.getItem();
        return new QrValidationResponse(
                qr.getQrToken(),
                qr.getStatus(),
                item.getId(),
                item.getItemName(),
                item.getSku(),
                item.getDescription(),
                item.getCategory(),
                item.getUnit(),
                availableQuantity);
    }
}
