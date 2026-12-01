package com.tracebox.inventory.stock;

import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.PageableUtil;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.stock.dto.StockRequestCreateRequest;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/user/stock-requests")
@PreAuthorize("hasRole('USER')")
@Tag(name = "User - Stock Requests")
public class StockRequestController {

    private static final Set<String> SORT_FIELDS = Set.of("id", "createdAt", "quantity", "status", "operation");

    private final StockRequestService stockRequestService;

    public StockRequestController(StockRequestService stockRequestService) {
        this.stockRequestService = stockRequestService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<StockRequestResponse>> submit(
            @AuthenticationPrincipal UserPrincipal user,
            @Valid @RequestBody StockRequestCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Stock request submitted and pending approval",
                        stockRequestService.submit(user.getId(), request)));
    }

    /** Own request history. Filters: status, from, to (yyyy-MM-dd, inclusive). */
    @GetMapping
    public ApiResponse<PageResponse<StockRequestResponse>> list(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, SORT_FIELDS, "createdAt");
        return ApiResponse.ok(stockRequestService.listOwn(user.getId(), status, from, to, pageable));
    }

    @GetMapping("/{id}")
    public ApiResponse<StockRequestResponse> get(@AuthenticationPrincipal UserPrincipal user,
                                                 @PathVariable Long id) {
        return ApiResponse.ok(stockRequestService.getOwn(user.getId(), id));
    }
}
