package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.enums.QrStatus;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.config.QrProperties;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.item.ItemRepository;
import com.tracebox.inventory.qrcode.dto.QrCodeResponse;
import com.tracebox.inventory.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QrCodeServiceTest {

    @Mock ItemQrCodeRepository qrRepository;
    @Mock ItemRepository itemRepository;
    @Mock QrImageGenerator imageGenerator;

    QrCodeService service;
    Item item;

    @BeforeEach
    void setUp() {
        service = new QrCodeService(qrRepository, itemRepository, new QrCodeMapper(),
                imageGenerator, new QrProperties("QR-", 300));
        item = TestData.item(1L, "LAP-1", TestData.user(1L, RoleName.ADMIN, "admin@test.com"));
    }

    private void stubSaveAssigningId(long id) {
        when(qrRepository.save(any(ItemQrCode.class))).thenAnswer(inv -> {
            ItemQrCode qr = inv.getArgument(0);
            ReflectionTestUtils.setField(qr, "id", id);
            return qr;
        });
    }

    @Test
    void generate_createsActiveCodeWithRandomOpaqueToken() {
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));
        when(qrRepository.findByItemIdAndStatus(1L, QrStatus.ACTIVE)).thenReturn(Optional.empty());
        when(qrRepository.existsByQrToken(anyString())).thenReturn(false);
        stubSaveAssigningId(7L);

        QrCodeResponse response = service.generate(1L, false);

        assertThat(response.qrToken()).matches("^QR-[0-9A-F]{16}$");
        assertThat(response.status()).isEqualTo(QrStatus.ACTIVE);
        assertThat(response.qrImageUrl()).isEqualTo("/api/v1/admin/qr/7/download");
    }

    @Test
    void generate_twoCodesNeverShareAToken() {
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));
        when(qrRepository.findByItemIdAndStatus(1L, QrStatus.ACTIVE)).thenReturn(Optional.empty());
        when(qrRepository.existsByQrToken(anyString())).thenReturn(false);
        stubSaveAssigningId(7L);

        assertThat(service.generate(1L, false).qrToken()).isNotEqualTo(service.generate(1L, false).qrToken());
    }

    @Test
    void generate_whenActiveCodeExists_requiresExplicitRegenerate() {
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));
        when(qrRepository.findByItemIdAndStatus(1L, QrStatus.ACTIVE))
                .thenReturn(Optional.of(TestData.qr(3L, item, "QR-OLD")));

        assertThatThrownBy(() -> service.generate(1L, false)).isInstanceOf(DuplicateResourceException.class);
        verify(qrRepository, never()).save(any());
    }

    @Test
    void regenerate_deactivatesAndFlushesOldCodeBeforeInsertingTheNewOne() {
        ItemQrCode old = TestData.qr(3L, item, "QR-OLD");
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));
        when(qrRepository.findByItemIdAndStatus(1L, QrStatus.ACTIVE)).thenReturn(Optional.of(old));
        when(qrRepository.existsByQrToken(anyString())).thenReturn(false);
        stubSaveAssigningId(8L);

        QrCodeResponse response = service.generate(1L, true);

        assertThat(old.getStatus()).isEqualTo(QrStatus.INACTIVE);
        assertThat(response.status()).isEqualTo(QrStatus.ACTIVE);
        InOrder order = inOrder(qrRepository);
        order.verify(qrRepository).saveAndFlush(old);       // must precede the INSERT (partial unique index)
        order.verify(qrRepository).save(any(ItemQrCode.class));
    }

    @Test
    void generate_forInactiveItem_isRejected() {
        item.setActive(false);
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.generate(1L, false)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void generate_forUnknownItem_isNotFound() {
        when(itemRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generate(99L, false)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deactivate_isIdempotent() {
        ItemQrCode qr = TestData.qr(3L, item, "QR-ABC");
        when(qrRepository.findWithItemById(3L)).thenReturn(Optional.of(qr));

        service.deactivate(3L);
        service.deactivate(3L);

        assertThat(qr.getStatus()).isEqualTo(QrStatus.INACTIVE);
        verify(qrRepository).save(qr);
    }

    @Test
    void download_ofDeactivatedCode_isRejected() {
        ItemQrCode qr = TestData.qr(3L, item, "QR-ABC");
        qr.setStatus(QrStatus.INACTIVE);
        when(qrRepository.findWithItemById(3L)).thenReturn(Optional.of(qr));

        assertThatThrownBy(() -> service.download(3L)).isInstanceOf(InvalidRequestException.class);
        verify(imageGenerator, never()).generatePng(anyString());
    }

    @Test
    void download_returnsPngNamedAfterSku() {
        ItemQrCode qr = TestData.qr(3L, item, "QR-ABC");
        when(qrRepository.findWithItemById(3L)).thenReturn(Optional.of(qr));
        when(imageGenerator.generatePng("QR-ABC")).thenReturn(new byte[]{1, 2, 3});

        QrCodeService.QrImageFile file = service.download(3L);

        assertThat(file.filename()).isEqualTo("qr-LAP-1.png");
        assertThat(file.content()).containsExactly(1, 2, 3);
    }
}
