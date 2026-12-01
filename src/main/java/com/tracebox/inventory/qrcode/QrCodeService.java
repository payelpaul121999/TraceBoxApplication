package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.enums.QrStatus;
import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.config.QrProperties;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.item.ItemRepository;
import com.tracebox.inventory.qrcode.dto.QrCodeResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/** Admin-side QR management: generate / regenerate, list, deactivate, download. */
@Service
public class QrCodeService {

    private static final int TOKEN_RANDOM_BYTES = 8;       // 64 bits -> 16 hex chars
    private static final int MAX_TOKEN_ATTEMPTS = 5;
    private static final String DOWNLOAD_PATH = "/api/v1/admin/qr/%d/download";

    private final ItemQrCodeRepository qrRepository;
    private final ItemRepository itemRepository;
    private final QrCodeMapper qrMapper;
    private final QrImageGenerator imageGenerator;
    private final QrProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public QrCodeService(ItemQrCodeRepository qrRepository,
                         ItemRepository itemRepository,
                         QrCodeMapper qrMapper,
                         QrImageGenerator imageGenerator,
                         QrProperties properties) {
        this.qrRepository = qrRepository;
        this.itemRepository = itemRepository;
        this.qrMapper = qrMapper;
        this.imageGenerator = imageGenerator;
        this.properties = properties;
    }

    /** PNG bytes plus a safe download file name. */
    public record QrImageFile(String filename, byte[] content) { }

    /**
     * Creates a new ACTIVE QR code for the item.
     * If the item already has an active code: 409 unless regenerate=true, in which case the old
     * code is deactivated first. At most one ACTIVE code per item is also enforced by a partial
     * unique index, so two racing requests cannot both succeed.
     */
    @Transactional
    public QrCodeResponse generate(Long itemId, boolean regenerate) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> ResourceNotFoundException.of("Item", itemId));
        if (!item.isActive()) {
            throw new InvalidRequestException("Cannot generate a QR code for an inactive item");
        }

        Optional<ItemQrCode> current = qrRepository.findByItemIdAndStatus(itemId, QrStatus.ACTIVE);
        if (current.isPresent()) {
            if (!regenerate) {
                throw new DuplicateResourceException(
                        "Item already has an active QR code. Use regenerate=true to replace it");
            }
            ItemQrCode old = current.get();
            old.setStatus(QrStatus.INACTIVE);
            // Flush now: Hibernate runs INSERTs before UPDATEs, which would otherwise violate the
            // one-active-QR-per-item unique index.
            qrRepository.saveAndFlush(old);
        }

        ItemQrCode qr = qrRepository.save(new ItemQrCode(item, newUniqueToken()));
        qr.setQrImageUrl(DOWNLOAD_PATH.formatted(qr.getId()));
        return qrMapper.toResponse(qr);
    }

    /** All QR records of an item (newest first), including deactivated ones. */
    @Transactional(readOnly = true)
    public List<QrCodeResponse> listForItem(Long itemId) {
        if (!itemRepository.existsById(itemId)) {
            throw ResourceNotFoundException.of("Item", itemId);
        }
        return qrRepository.findByItemIdOrderByCreatedAtDesc(itemId).stream()
                .map(qrMapper::toResponse)
                .toList();
    }

    /** Idempotent: deactivating an already inactive code just returns it. */
    @Transactional
    public QrCodeResponse deactivate(Long qrId) {
        ItemQrCode qr = findQr(qrId);
        if (qr.isActive()) {
            qr.setStatus(QrStatus.INACTIVE);
            qrRepository.save(qr);
        }
        return qrMapper.toResponse(qr);
    }

    /** Only active codes can be downloaded, so a dead label is never printed by mistake. */
    @Transactional(readOnly = true)
    public QrImageFile download(Long qrId) {
        ItemQrCode qr = findQr(qrId);
        if (!qr.isActive()) {
            throw new InvalidRequestException("QR code is deactivated and cannot be downloaded");
        }
        byte[] png = imageGenerator.generatePng(qr.getQrToken());
        return new QrImageFile("qr-" + qr.getItem().getSku() + ".png", png);
    }

    private ItemQrCode findQr(Long qrId) {
        return qrRepository.findWithItemById(qrId)
                .orElseThrow(() -> ResourceNotFoundException.of("QR code", qrId));
    }

    /** e.g. QR-8F7A92BC1D3E5A07 : prefix + 64 random bits from SecureRandom, collision-checked. */
    private String newUniqueToken() {
        byte[] bytes = new byte[TOKEN_RANDOM_BYTES];
        for (int attempt = 0; attempt < MAX_TOKEN_ATTEMPTS; attempt++) {
            secureRandom.nextBytes(bytes);
            String token = properties.tokenPrefix() + HexFormat.of().withUpperCase().formatHex(bytes);
            if (!qrRepository.existsByQrToken(token)) {
                return token;
            }
        }
        throw new IllegalStateException("Could not generate a unique QR token");
    }
}
