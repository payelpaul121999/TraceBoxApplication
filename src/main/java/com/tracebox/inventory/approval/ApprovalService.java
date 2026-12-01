package com.tracebox.inventory.approval;

import com.tracebox.inventory.approval.dto.ApprovalDetailResponse;
import com.tracebox.inventory.approval.dto.ApprovalHistoryResponse;
import com.tracebox.inventory.common.enums.ApprovalAction;
import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.common.exception.InsufficientStockException;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.RequestAlreadyProcessedException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.DateRangeUtil;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.stock.StockRequestMapper;
import com.tracebox.inventory.stock.StockRequestSpecifications;
import com.tracebox.inventory.stock.StockUpdateRequest;
import com.tracebox.inventory.stock.StockUpdateRequestRepository;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import com.tracebox.inventory.transaction.StockTransaction;
import com.tracebox.inventory.transaction.StockTransactionRepository;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Admin decisions on stock requests.
 *
 * Concurrency design (PostgreSQL, default READ COMMITTED isolation):
 *   1. The request row is locked first (SELECT ... FOR UPDATE). A second admin acting on the same
 *      request blocks here, then sees a non-PENDING status and gets 409. No duplicate decision.
 *   2. For approvals, the inventory row is locked second. Concurrent approvals for different
 *      requests of the same item queue on this row, so each one reads the latest committed
 *      quantity before checking for negative stock and computing previous/new quantity.
 *   The fixed lock order (request -> inventory) rules out deadlocks.
 *   3. Request status, inventory, stock transaction and approval history are written in ONE
 *      transaction. Any exception (e.g. insufficient stock) rolls everything back and the
 *      request stays PENDING.
 *   4. Unique constraints on approval_history.request_id and stock_transactions.request_id plus
 *      CHECK (available_quantity >= 0) act as a last line of defence at the database level.
 */
@Service
public class ApprovalService {

    private final StockUpdateRequestRepository requestRepository;
    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository transactionRepository;
    private final ApprovalHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final StockRequestMapper requestMapper;
    private final ApprovalMapper approvalMapper;

    public ApprovalService(StockUpdateRequestRepository requestRepository,
                           InventoryRepository inventoryRepository,
                           StockTransactionRepository transactionRepository,
                           ApprovalHistoryRepository historyRepository,
                           UserRepository userRepository,
                           StockRequestMapper requestMapper,
                           ApprovalMapper approvalMapper) {
        this.requestRepository = requestRepository;
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.requestMapper = requestMapper;
        this.approvalMapper = approvalMapper;
    }

    // ------------------------------------------------------------------ decisions

    @Transactional
    public StockRequestResponse approve(Long requestId, Long adminId, String comments) {
        StockUpdateRequest request = lockPendingRequest(requestId);          // lock #1
        User admin = loadAdmin(adminId);

        Item item = request.getItem();
        if (!item.isActive()) {
            throw new InvalidRequestException(
                    "The item is inactive, so this request cannot be approved. Reject it instead");
        }

        Inventory inventory = inventoryRepository.findByItemIdForUpdate(item.getId())   // lock #2
                .orElseThrow(() -> ResourceNotFoundException.of("Inventory for item", item.getId()));

        int previous = inventory.getAvailableQuantity();
        int updated = computeNewQuantity(request.getOperation(), previous, request.getQuantity());

        inventory.setAvailableQuantity(updated);
        inventoryRepository.save(inventory);

        markReviewed(request, admin, RequestStatus.APPROVED);
        requestRepository.save(request);

        transactionRepository.save(new StockTransaction(
                item, request, request.getOperation(), request.getQuantity(), previous, updated, admin));
        historyRepository.save(new ApprovalHistory(request, admin, ApprovalAction.APPROVED, clean(comments)));

        return requestMapper.toResponse(request);
    }

    /** Rejection never touches inventory and never creates a stock transaction. */
    @Transactional
    public StockRequestResponse reject(Long requestId, Long adminId, String reason, String comments) {
        StockUpdateRequest request = lockPendingRequest(requestId);
        User admin = loadAdmin(adminId);

        String cleanReason = reason.trim();
        markReviewed(request, admin, RequestStatus.REJECTED);
        request.setRejectionReason(cleanReason);
        requestRepository.save(request);

        String cleanComments = clean(comments);
        historyRepository.save(new ApprovalHistory(request, admin, ApprovalAction.REJECTED,
                cleanComments != null ? cleanComments : cleanReason));

        return requestMapper.toResponse(request);
    }

    // ------------------------------------------------------------------ queries

    /** Requests filtered by optional status and date range (pending queue = status PENDING). */
    @Transactional(readOnly = true)
    public PageResponse<StockRequestResponse> listRequests(RequestStatus status, LocalDate from, LocalDate to,
                                                           Pageable pageable) {
        DateRangeUtil.validate(from, to);
        var spec = StockRequestSpecifications.filter(
                status, DateRangeUtil.startInclusive(from), DateRangeUtil.endExclusive(to), null);
        return PageResponse.from(requestRepository.findAll(spec, pageable).map(requestMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public ApprovalDetailResponse getDetail(Long requestId) {
        StockUpdateRequest request = requestRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> ResourceNotFoundException.of("Stock request", requestId));
        Long itemId = request.getItem().getId();
        int currentStock = inventoryRepository.findByItemId(itemId)
                .map(Inventory::getAvailableQuantity)
                .orElseThrow(() -> ResourceNotFoundException.of("Inventory for item", itemId));
        ApprovalHistoryResponse decision = historyRepository.findByRequestId(requestId)
                .map(approvalMapper::toResponse)
                .orElse(null);
        return new ApprovalDetailResponse(requestMapper.toResponse(request), currentStock, decision);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApprovalHistoryResponse> history(ApprovalAction action, LocalDate from, LocalDate to,
                                                         Pageable pageable) {
        DateRangeUtil.validate(from, to);
        var spec = ApprovalHistorySpecifications.filter(
                action, DateRangeUtil.startInclusive(from), DateRangeUtil.endExclusive(to));
        return PageResponse.from(historyRepository.findAll(spec, pageable).map(approvalMapper::toResponse));
    }

    // ------------------------------------------------------------------ helpers

    /** SELECT ... FOR UPDATE on the request; refuses anything that is not PENDING. */
    private StockUpdateRequest lockPendingRequest(Long requestId) {
        StockUpdateRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> ResourceNotFoundException.of("Stock request", requestId));
        if (!request.isPending()) {
            throw new RequestAlreadyProcessedException("Stock request " + requestId
                    + " has already been " + request.getStatus().name().toLowerCase());
        }
        return request;
    }

    private User loadAdmin(Long adminId) {
        return userRepository.findById(adminId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", adminId));
    }

    private void markReviewed(StockUpdateRequest request, User admin, RequestStatus newStatus) {
        request.setStatus(newStatus);
        request.setReviewedBy(admin);
        request.setReviewedAt(Instant.now());
    }

    private int computeNewQuantity(StockOperation operation, int previous, int quantity) {
        return switch (operation) {
            case STOCK_IN -> {
                try {
                    yield Math.addExact(previous, quantity);
                } catch (ArithmeticException e) {
                    throw new InvalidRequestException("Resulting stock would exceed the maximum supported quantity");
                }
            }
            case STOCK_OUT -> {
                if (quantity > previous) {
                    throw new InsufficientStockException(String.format(
                            "Insufficient stock: %d available, %d requested", previous, quantity));
                }
                yield previous - quantity;
            }
        };
    }

    private static String clean(String text) {
        return (text == null || text.isBlank()) ? null : text.trim();
    }
}
