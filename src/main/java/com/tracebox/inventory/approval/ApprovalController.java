package com.tracebox.inventory.approval;

import com.tracebox.inventory.approval.dto.ApprovalDetailResponse;
import com.tracebox.inventory.approval.dto.ApprovalHistoryResponse;
import com.tracebox.inventory.approval.dto.ApproveRequest;
import com.tracebox.inventory.approval.dto.RejectRequest;
import com.tracebox.inventory.common.enums.ApprovalAction;
import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.PageableUtil;
import com.tracebox.inventory.security.UserPrincipal;
import com.tracebox.inventory.stock.dto.StockRequestResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v1/admin/approvals")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Approvals")
public class ApprovalController {

    private static final Set<String> REQUEST_SORT_FIELDS =
            Set.of("id", "createdAt", "quantity", "status", "operation", "reviewedAt");
    private static final Set<String> HISTORY_SORT_FIELDS = Set.of("id", "createdAt", "action");

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    /** Pending queue, oldest first by default. Optional date filters (yyyy-MM-dd, inclusive, UTC). */
    @GetMapping("/pending")
    public ApiResponse<PageResponse<StockRequestResponse>> pending(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, REQUEST_SORT_FIELDS, "createdAt");
        return ApiResponse.ok(approvalService.listRequests(RequestStatus.PENDING, from, to, pageable));
    }

    /** All requests, filterable by status and date range (extra endpoint beyond the core list). */
    @GetMapping
    public ApiResponse<PageResponse<StockRequestResponse>> listRequests(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, REQUEST_SORT_FIELDS, "createdAt");
        return ApiResponse.ok(approvalService.listRequests(status, from, to, pageable));
    }

    /** Decision history, filterable by action (APPROVED / REJECTED) and date range. */
    @GetMapping("/history")
    public ApiResponse<PageResponse<ApprovalHistoryResponse>> history(
            @RequestParam(required = false) ApprovalAction action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, HISTORY_SORT_FIELDS, "createdAt");
        return ApiResponse.ok(approvalService.history(action, from, to, pageable));
    }

    @GetMapping("/{requestId}")
    public ApiResponse<ApprovalDetailResponse> detail(@PathVariable Long requestId) {
        return ApiResponse.ok(approvalService.getDetail(requestId));
    }

    /** Body is optional: {"comments": "..."} */
    @PostMapping("/{requestId}/approve")
    public ApiResponse<StockRequestResponse> approve(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) ApproveRequest body) {
        String comments = body == null ? null : body.comments();
        return ApiResponse.ok("Stock request approved and inventory updated",
                approvalService.approve(requestId, admin.getId(), comments));
    }

    /** A rejection reason is mandatory. */
    @PostMapping("/{requestId}/reject")
    public ApiResponse<StockRequestResponse> reject(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable Long requestId,
            @Valid @RequestBody RejectRequest body) {
        return ApiResponse.ok("Stock request rejected",
                approvalService.reject(requestId, admin.getId(), body.reason(), body.comments()));
    }
}
