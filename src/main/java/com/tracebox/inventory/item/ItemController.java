package com.tracebox.inventory.item;

import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.common.util.PageableUtil;
import com.tracebox.inventory.item.dto.ItemCreateRequest;
import com.tracebox.inventory.item.dto.ItemResponse;
import com.tracebox.inventory.item.dto.ItemUpdateRequest;
import com.tracebox.inventory.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/items")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Items")
public class ItemController {

    /** Whitelist of sortable properties (availableQuantity is not sortable here). */
    private static final Set<String> SORT_FIELDS =
            Set.of("id", "itemName", "sku", "category", "minStockLevel", "createdAt", "updatedAt");

    private final ItemService itemService;

    public ItemController(ItemService itemService) {
        this.itemService = itemService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ItemResponse>> create(@AuthenticationPrincipal UserPrincipal admin,
                                                            @Valid @RequestBody ItemCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Item created", itemService.create(request, admin.getId())));
    }

    /** List all items; optional filters: category, active. */
    @GetMapping
    public ApiResponse<PageResponse<ItemResponse>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, SORT_FIELDS, "createdAt");
        return ApiResponse.ok(itemService.search(null, category, active, pageable));
    }

    /** Search by name or SKU (case-insensitive, partial match); category and active are optional filters. */
    @GetMapping("/search")
    public ApiResponse<PageResponse<ItemResponse>> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        var pageable = PageableUtil.of(page, size, sortBy, direction, SORT_FIELDS, "createdAt");
        return ApiResponse.ok(itemService.search(q, category, active, pageable));
    }

    @GetMapping("/{id}")
    public ApiResponse<ItemResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(itemService.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ItemResponse> update(@PathVariable Long id,
                                            @Valid @RequestBody ItemUpdateRequest request) {
        return ApiResponse.ok("Item updated", itemService.update(id, request));
    }

    /** Soft delete: deactivates the item. */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deactivate(@PathVariable Long id) {
        itemService.deactivate(id);
        return ApiResponse.message("Item deactivated");
    }
}
