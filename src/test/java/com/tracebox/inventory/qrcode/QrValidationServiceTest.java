package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.enums.QrStatus;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.exception.InvalidQrCodeException;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.qrcode.dto.QrValidationResponse;
import com.tracebox.inventory.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QrValidationServiceTest {

    @Mock ItemQrCodeRepository qrRepository;
    @Mock InventoryRepository inventoryRepository;

    QrValidationService service;
    Item item;

    @BeforeEach
    void setUp() {
        service = new QrValidationService(qrRepository, inventoryRepository, new QrCodeMapper());
        item = TestData.item(1L, "LAP-1", TestData.user(1L, RoleName.ADMIN, "admin@test.com"));
    }

    @Test
    void validCode_returnsItemDetailsAndCurrentStock() {
        when(qrRepository.findByQrToken("QR-ABC")).thenReturn(Optional.of(TestData.qr(3L, item, "QR-ABC")));
        when(inventoryRepository.findByItemId(1L)).thenReturn(Optional.of(new Inventory(item, 20)));

        QrValidationResponse response = service.validate("  QR-ABC ");

        assertThat(response.itemName()).isEqualTo("Laptop");
        assertThat(response.category()).isEqualTo("Electronics");
        assertThat(response.unit()).isEqualTo("pcs");
        assertThat(response.availableQuantity()).isEqualTo(20);
        assertThat(response.qrStatus()).isEqualTo(QrStatus.ACTIVE);
    }

    @Test
    void unknownToken_isRejected() {
        when(qrRepository.findByQrToken("QR-NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.validate("QR-NOPE"))
                .isInstanceOf(InvalidQrCodeException.class)
                .hasMessageContaining("Invalid QR code");
    }

    @Test
    void deactivatedCode_isRejected() {
        ItemQrCode qr = TestData.qr(3L, item, "QR-ABC");
        qr.setStatus(QrStatus.INACTIVE);
        when(qrRepository.findByQrToken("QR-ABC")).thenReturn(Optional.of(qr));

        assertThatThrownBy(() -> service.validate("QR-ABC"))
                .isInstanceOf(InvalidQrCodeException.class)
                .hasMessageContaining("deactivated");
    }

    @Test
    void activeCodeOfInactiveItem_isRejected() {
        item.setActive(false);
        when(qrRepository.findByQrToken("QR-ABC")).thenReturn(Optional.of(TestData.qr(3L, item, "QR-ABC")));

        assertThatThrownBy(() -> service.validate("QR-ABC"))
                .isInstanceOf(InvalidQrCodeException.class)
                .hasMessageContaining("no longer active");
    }

    @Test
    void nullToken_isTreatedAsInvalid() {
        when(qrRepository.findByQrToken("")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireUsableQr(null)).isInstanceOf(InvalidQrCodeException.class);
    }
}
