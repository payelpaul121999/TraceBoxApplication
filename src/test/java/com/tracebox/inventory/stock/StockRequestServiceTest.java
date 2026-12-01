package com.tracebox.inventory.stock;

import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.common.exception.InvalidQrCodeException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.item.ItemRepository;
import com.tracebox.inventory.qrcode.ItemQrCode;
import com.tracebox.inventory.qrcode.QrValidationService;
import com.tracebox.inventory.stock.dto.StockRequestCreateRequest;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import com.tracebox.inventory.support.TestData;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockRequestServiceTest {

    @Mock StockUpdateRequestRepository requestRepository;
    @Mock ItemRepository itemRepository;
    @Mock UserRepository userRepository;
    @Mock QrValidationService qrValidationService;

    StockRequestService service;
    User user;
    Item item;

    @BeforeEach
    void setUp() {
        service = new StockRequestService(requestRepository, itemRepository, userRepository,
                qrValidationService, new StockRequestMapper());
        user = TestData.user(5L, RoleName.USER, "user@test.com");
        item = TestData.item(1L, "LAP-1", TestData.user(1L, RoleName.ADMIN, "admin@test.com"));
    }

    @Test
    void submitByQrToken_createsPendingRequestLinkedToTheScannedCode() {
        ItemQrCode qr = TestData.qr(3L, item, "QR-ABC");
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(qrValidationService.requireUsableQr("QR-ABC")).thenReturn(qr);
        when(requestRepository.save(any(StockUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        StockRequestResponse response = service.submit(5L,
                new StockRequestCreateRequest(null, "QR-ABC", StockOperation.STOCK_IN, 5, "  restock "));

        assertThat(response.status()).isEqualTo(RequestStatus.PENDING);
        assertThat(response.operation()).isEqualTo(StockOperation.STOCK_IN);
        assertThat(response.quantity()).isEqualTo(5);
        assertThat(response.qrCodeId()).isEqualTo(3L);
        assertThat(response.remarks()).isEqualTo("restock");
        assertThat(response.reviewedById()).isNull();
        ArgumentCaptor<StockUpdateRequest> saved = ArgumentCaptor.forClass(StockUpdateRequest.class);
        verify(requestRepository).save(saved.capture());
        assertThat(saved.getValue().isPending()).isTrue();
    }

    @Test
    void submitWithInvalidQr_isRejectedAndNothingIsSaved() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(qrValidationService.requireUsableQr("QR-BAD")).thenThrow(new InvalidQrCodeException("Invalid QR code"));

        assertThatThrownBy(() -> service.submit(5L,
                new StockRequestCreateRequest(null, "QR-BAD", StockOperation.STOCK_OUT, 1, null)))
                .isInstanceOf(InvalidQrCodeException.class);
        verify(requestRepository, never()).save(any());
    }

    @Test
    void submitWithItemIdThatDoesNotMatchTheQr_isRejected() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(qrValidationService.requireUsableQr("QR-ABC")).thenReturn(TestData.qr(3L, item, "QR-ABC"));

        assertThatThrownBy(() -> service.submit(5L,
                new StockRequestCreateRequest(2L, "QR-ABC", StockOperation.STOCK_IN, 1, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void submitByItemId_forInactiveItem_isRejected() {
        item.setActive(false);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.submit(5L,
                new StockRequestCreateRequest(1L, null, StockOperation.STOCK_IN, 1, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("inactive");
        verify(requestRepository, never()).save(any());
    }

    @Test
    void submitByItemId_forUnknownItem_isNotFound() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(itemRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(5L,
                new StockRequestCreateRequest(99L, null, StockOperation.STOCK_IN, 1, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getOwn_ofSomeoneElsesRequest_looksLikeNotFound() {
        when(requestRepository.findByIdAndUserId(10L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOwn(5L, 10L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---- bean-validation rules of the request DTO (quantity > 0, operation, item identified) ----

    @Test
    void requestDto_enforcesPositiveQuantityOperationAndItemIdentification() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(
                new StockRequestCreateRequest(null, "QR-ABC", StockOperation.STOCK_IN, 1, null))).isEmpty();
        assertThat(validator.validate(
                new StockRequestCreateRequest(null, "QR-ABC", StockOperation.STOCK_IN, 0, null))).isNotEmpty();
        assertThat(validator.validate(
                new StockRequestCreateRequest(null, "QR-ABC", StockOperation.STOCK_IN, -3, null))).isNotEmpty();
        assertThat(validator.validate(
                new StockRequestCreateRequest(null, "QR-ABC", null, 1, null))).isNotEmpty();
        assertThat(validator.validate(
                new StockRequestCreateRequest(null, null, StockOperation.STOCK_IN, 1, null))).isNotEmpty();
        assertThat(validator.validate(
                new StockRequestCreateRequest(null, "not-a-qr", StockOperation.STOCK_IN, 1, null))).isNotEmpty();
    }
}
