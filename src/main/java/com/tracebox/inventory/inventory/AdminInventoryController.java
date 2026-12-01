package com.tracebox.inventory.inventory;

import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.PageableUtil;
import com.tracebox.inventory.inventory.dto.InventoryResponse;
import com.tracebox.inventory.transaction.StockTransactionService;
import com.tracebox.inventory.transaction.dto.StockTransactionResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/inventory")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Inventory")
public class AdminInventoryController {

    private static final Set<String> INVENTORY_SORT_FIELDS = Set.of(
            "id", "availableQuantity", "updatedAt", "item.itemName", "item.sku", "item.category");
    private static final Set<String> TRANSACTION_SORT_FIELDS =
            Set.of("id", "createdAt", "quantity", "transactionType");

    private final InventoryService inventoryService;
    private final StockTransactionService transactionService;

    public AdminInventoryController(InventoryService inventoryService,
                                    StockTransactionService transactionService) {
        this.inventoryService = inventoryService;
        this.transactionService = transactionService;
    }

    @GetMapping
    public ApiResponse<PageResponse<InventoryResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "item.itemName") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, INVENTORY_SORT_FIELDS, "item.itemName");
        return ApiResponse.ok(inventoryService.listAll(pageable));
    }

    /** Lowest stock first by default. */
    @GetMapping("/low-stock")
    public ApiResponse<PageResponse<InventoryResponse>> lowStock(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "availableQuantity") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, INVENTORY_SORT_FIELDS, "availableQuantity");
        return ApiResponse.ok(inventoryService.listLowStock(pageable));
    }

    @GetMapping("/{itemId}/transactions")
    public ApiResponse<PageResponse<StockTransactionResponse>> transactions(
            @PathVariable Long itemId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, TRANSACTION_SORT_FIELDS, "createdAt");
        return ApiResponse.ok(transactionService.listForItem(itemId, pageable));
    }
}
