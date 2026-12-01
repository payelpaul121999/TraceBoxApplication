package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.exception.InvalidQrCodeException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.qrcode.dto.QrValidationResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Backend validation of scanned tokens. The token is the only thing the QR image contains. */
@Service
public class QrValidationService {

    private final ItemQrCodeRepository qrRepository;
    private final InventoryRepository inventoryRepository;
    private final QrCodeMapper qrMapper;

    public QrValidationService(ItemQrCodeRepository qrRepository,
                               InventoryRepository inventoryRepository,
                               QrCodeMapper qrMapper) {
        this.qrRepository = qrRepository;
        this.inventoryRepository = inventoryRepository;
        this.qrMapper = qrMapper;
    }

    /** Returns item details and current stock for a usable code, otherwise throws InvalidQrCodeException. */
    @Transactional(readOnly = true)
    public QrValidationResponse validate(String token) {
        ItemQrCode qr = requireUsableQr(token);
        Long itemId = qr.getItem().getId();
        int available = inventoryRepository.findByItemId(itemId)
                .map(Inventory::getAvailableQuantity)
                .orElseThrow(() -> ResourceNotFoundException.of("Inventory for item", itemId));
        return qrMapper.toValidationResponse(qr, available);
    }

    /**
     * The single place that decides whether a token may be used: it must exist, be ACTIVE and
     * belong to an active item. Also used when a stock request is submitted with a QR token.
     */
    public ItemQrCode requireUsableQr(String token) {
        String normalized = token == null ? "" : token.trim();
        ItemQrCode qr = qrRepository.findByQrToken(normalized)
                .orElseThrow(() -> new InvalidQrCodeException("Invalid QR code"));
        if (!qr.isActive()) {
            throw new InvalidQrCodeException("QR code has been deactivated");
        }
        if (!qr.getItem().isActive()) {
            throw new InvalidQrCodeException("The item for this QR code is no longer active");
        }
        return qr;
    }
}
