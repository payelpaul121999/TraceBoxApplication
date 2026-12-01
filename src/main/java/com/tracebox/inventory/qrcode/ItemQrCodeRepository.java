package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.enums.QrStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ItemQrCodeRepository extends JpaRepository<ItemQrCode, Long> {

    /** Item is fetched with the QR code: validation always needs both. */
    @EntityGraph(attributePaths = "item")
    Optional<ItemQrCode> findByQrToken(String qrToken);

    @EntityGraph(attributePaths = "item")
    Optional<ItemQrCode> findWithItemById(Long id);

    Optional<ItemQrCode> findByItemIdAndStatus(Long itemId, QrStatus status);

    List<ItemQrCode> findByItemIdOrderByCreatedAtDesc(Long itemId);

    boolean existsByQrToken(String qrToken);
}
