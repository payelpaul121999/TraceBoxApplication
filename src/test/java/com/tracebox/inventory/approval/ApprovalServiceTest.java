package com.tracebox.inventory.approval;

import com.tracebox.inventory.common.enums.ApprovalAction;
import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.common.exception.InsufficientStockException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.RequestAlreadyProcessedException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.stock.StockRequestMapper;
import com.tracebox.inventory.stock.StockUpdateRequest;
import com.tracebox.inventory.stock.StockUpdateRequestRepository;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import com.tracebox.inventory.support.TestData;
import com.tracebox.inventory.transaction.StockTransaction;
import com.tracebox.inventory.transaction.StockTransactionRepository;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserRepository;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock StockUpdateRequestRepository requestRepository;
    @Mock InventoryRepository inventoryRepository;
    @Mock StockTransactionRepository transactionRepository;
    @Mock ApprovalHistoryRepository historyRepository;
    @Mock UserRepository userRepository;

    ApprovalService service;
    User admin;
    User requester;
    Item item;

    @BeforeEach
    void setUp() {
        service = new ApprovalService(requestRepository, inventoryRepository, transactionRepository,
                historyRepository, userRepository, new StockRequestMapper(), new ApprovalMapper());
        admin = TestData.user(99L, RoleName.ADMIN, "admin@test.com");
        requester = TestData.user(5L, RoleName.USER, "user@test.com");
        item = TestData.item(1L, "LAP-1", admin);
    }

    private StockUpdateRequest pendingRequest(StockOperation operation, int quantity) {
        StockUpdateRequest request = TestData.request(10L, item, null, requester, operation, quantity);
        when(requestRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(request));
        return request;
    }

    private void stubAdmin() {
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));
    }

    // ------------------------------------------------------------------ approve

    @Test
    void approveStockIn_updatesInventory20to25_andWritesTransactionAndHistory() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_IN, 5);
        Inventory inventory = new Inventory(item, 20);
        stubAdmin();
        when(inventoryRepository.findByItemIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        StockRequestResponse response = service.approve(10L, 99L, "  looks good ");

        assertThat(inventory.getAvailableQuantity()).isEqualTo(25);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(request.getReviewedBy()).isSameAs(admin);
        assertThat(request.getReviewedAt()).isNotNull();
        assertThat(response.status()).isEqualTo(RequestStatus.APPROVED);

        ArgumentCaptor<StockTransaction> tx = ArgumentCaptor.forClass(StockTransaction.class);
        verify(transactionRepository).save(tx.capture());
        assertThat(tx.getValue().getPreviousQuantity()).isEqualTo(20);
        assertThat(tx.getValue().getNewQuantity()).isEqualTo(25);
        assertThat(tx.getValue().getQuantity()).isEqualTo(5);
        assertThat(tx.getValue().getTransactionType()).isEqualTo(StockOperation.STOCK_IN);
        assertThat(tx.getValue().getApprovedBy()).isSameAs(admin);

        ArgumentCaptor<ApprovalHistory> history = ArgumentCaptor.forClass(ApprovalHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getAction()).isEqualTo(ApprovalAction.APPROVED);
        assertThat(history.getValue().getComments()).isEqualTo("looks good");
        assertThat(history.getValue().getAdmin()).isSameAs(admin);
    }

    @Test
    void approveStockOut_decreasesInventory() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_OUT, 8);
        Inventory inventory = new Inventory(item, 20);
        stubAdmin();
        when(inventoryRepository.findByItemIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        service.approve(10L, 99L, null);

        assertThat(inventory.getAvailableQuantity()).isEqualTo(12);
        ArgumentCaptor<StockTransaction> tx = ArgumentCaptor.forClass(StockTransaction.class);
        verify(transactionRepository).save(tx.capture());
        assertThat(tx.getValue().getTransactionType()).isEqualTo(StockOperation.STOCK_OUT);
        assertThat(tx.getValue().getNewQuantity()).isEqualTo(12);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.APPROVED);
    }

    @Test
    void approveStockOut_canBringStockExactlyToZero() {
        pendingRequest(StockOperation.STOCK_OUT, 20);
        Inventory inventory = new Inventory(item, 20);
        stubAdmin();
        when(inventoryRepository.findByItemIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        service.approve(10L, 99L, null);

        assertThat(inventory.getAvailableQuantity()).isZero();
    }

    @Test
    void approveStockOut_exceedingStock_failsWithoutAnyChange() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_OUT, 5);
        Inventory inventory = new Inventory(item, 3);
        stubAdmin();
        when(inventoryRepository.findByItemIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> service.approve(10L, 99L, null))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("3 available")
                .hasMessageContaining("5 requested");

        assertThat(inventory.getAvailableQuantity()).isEqualTo(3);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.PENDING);
        verify(transactionRepository, never()).save(any());
        verify(historyRepository, never()).save(any());
    }

    @Test
    void approveStockIn_thatWouldOverflow_isRejected() {
        pendingRequest(StockOperation.STOCK_IN, 10);
        Inventory inventory = new Inventory(item, Integer.MAX_VALUE - 5);
        stubAdmin();
        when(inventoryRepository.findByItemIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> service.approve(10L, 99L, null)).isInstanceOf(InvalidRequestException.class);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(Integer.MAX_VALUE - 5);
    }

    @Test
    void approveTwice_secondAttemptIsRefused_andInventoryIsNotTouched() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_IN, 5);
        request.setStatus(RequestStatus.APPROVED);

        assertThatThrownBy(() -> service.approve(10L, 99L, null))
                .isInstanceOf(RequestAlreadyProcessedException.class)
                .hasMessageContaining("already been approved");
        verifyNoInteractions(inventoryRepository, transactionRepository, historyRepository);
    }

    @Test
    void approveARejectedRequest_isRefused() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_IN, 5);
        request.setStatus(RequestStatus.REJECTED);

        assertThatThrownBy(() -> service.approve(10L, 99L, null))
                .isInstanceOf(RequestAlreadyProcessedException.class)
                .hasMessageContaining("already been rejected");
        verifyNoInteractions(inventoryRepository);
    }

    @Test
    void approve_whenItemWasDeactivated_isRefused() {
        pendingRequest(StockOperation.STOCK_IN, 5);
        item.setActive(false);
        stubAdmin();

        assertThatThrownBy(() -> service.approve(10L, 99L, null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("inactive");
        verifyNoInteractions(inventoryRepository, transactionRepository);
    }

    @Test
    void approve_unknownRequest_isNotFound() {
        when(requestRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(404L, 99L, null)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ reject

    @Test
    void reject_marksRejected_storesReason_andNeverTouchesInventory() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_IN, 5);
        stubAdmin();

        StockRequestResponse response = service.reject(10L, 99L, "  Wrong item scanned ", null);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.REJECTED);
        assertThat(request.getRejectionReason()).isEqualTo("Wrong item scanned");
        assertThat(request.getReviewedBy()).isSameAs(admin);
        assertThat(response.rejectionReason()).isEqualTo("Wrong item scanned");

        ArgumentCaptor<ApprovalHistory> history = ArgumentCaptor.forClass(ApprovalHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getAction()).isEqualTo(ApprovalAction.REJECTED);
        assertThat(history.getValue().getComments()).isEqualTo("Wrong item scanned");   // falls back to the reason
        verifyNoInteractions(inventoryRepository, transactionRepository);
    }

    @Test
    void reject_keepsExplicitCommentsInHistory() {
        pendingRequest(StockOperation.STOCK_OUT, 1);
        stubAdmin();

        service.reject(10L, 99L, "Not allowed", "Talk to your manager");

        ArgumentCaptor<ApprovalHistory> history = ArgumentCaptor.forClass(ApprovalHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getComments()).isEqualTo("Talk to your manager");
    }

    @Test
    void rejectAfterApproval_isRefused() {
        StockUpdateRequest request = pendingRequest(StockOperation.STOCK_IN, 5);
        request.setStatus(RequestStatus.APPROVED);

        assertThatThrownBy(() -> service.reject(10L, 99L, "too late", null))
                .isInstanceOf(RequestAlreadyProcessedException.class);
        verifyNoInteractions(historyRepository, inventoryRepository);
    }
}
