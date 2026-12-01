package com.tracebox.inventory.stock;

import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.exception.InvalidRequestException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.DateRangeUtil;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.item.ItemRepository;
import com.tracebox.inventory.qrcode.ItemQrCode;
import com.tracebox.inventory.qrcode.QrValidationService;
import com.tracebox.inventory.stock.dto.StockRequestCreateRequest;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * User-side stock requests. Submitting a request NEVER touches inventory: it only records a
 * PENDING request. Inventory changes happen exclusively when an admin approves (Phase 7).
 */
@Service
public class StockRequestService {

    private final StockUpdateRequestRepository requestRepository;
    private final ItemRepository itemRepository;
    private final UserRepository userRepository;
    private final QrValidationService qrValidationService;
    private final StockRequestMapper mapper;

    public StockRequestService(StockUpdateRequestRepository requestRepository,
                               ItemRepository itemRepository,
                               UserRepository userRepository,
                               QrValidationService qrValidationService,
                               StockRequestMapper mapper) {
        this.requestRepository = requestRepository;
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
        this.qrValidationService = qrValidationService;
        this.mapper = mapper;
    }

    @Transactional
    public StockRequestResponse submit(Long userId, StockRequestCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", userId));

        Item item;
        ItemQrCode qrCode = null;
        if (request.qrToken() != null && !request.qrToken().isBlank()) {
            // Scanned token: must exist, be ACTIVE and belong to an active item
            qrCode = qrValidationService.requireUsableQr(request.qrToken());
            item = qrCode.getItem();
            if (request.itemId() != null && !request.itemId().equals(item.getId())) {
                throw new InvalidRequestException("itemId does not match the scanned QR code");
            }
        } else {
            item = itemRepository.findById(request.itemId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Item", request.itemId()));
            if (!item.isActive()) {
                throw new InvalidRequestException("Stock requests cannot be submitted for an inactive item");
            }
        }

        StockUpdateRequest saved = requestRepository.save(mapper.toEntity(request, item, qrCode, user));
        return mapper.toResponse(saved);
    }

    /** The caller's own requests only. All filters optional; dates are inclusive UTC days. */
    @Transactional(readOnly = true)
    public PageResponse<StockRequestResponse> listOwn(Long userId, RequestStatus status,
                                                      LocalDate from, LocalDate to, Pageable pageable) {
        DateRangeUtil.validate(from, to);
        var spec = StockRequestSpecifications.filter(
                status, DateRangeUtil.startInclusive(from), DateRangeUtil.endExclusive(to), userId);
        return PageResponse.from(requestRepository.findAll(spec, pageable).map(mapper::toResponse));
    }

    /**
     * Ownership is part of the query, so another user's request is indistinguishable from a
     * non-existent one (404 in both cases, nothing leaks about its existence).
     */
    @Transactional(readOnly = true)
    public StockRequestResponse getOwn(Long userId, Long requestId) {
        return requestRepository.findByIdAndUserId(requestId, userId)
                .map(mapper::toResponse)
                .orElseThrow(() -> ResourceNotFoundException.of("Stock request", requestId));
    }
}
