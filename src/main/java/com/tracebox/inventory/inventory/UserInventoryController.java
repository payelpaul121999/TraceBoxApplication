package com.tracebox.inventory.inventory;

import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.inventory.dto.InventoryResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/user/inventory")
@PreAuthorize("hasRole('USER')")
@Tag(name = "User - Inventory")
public class UserInventoryController {

    private final InventoryService inventoryService;

    public UserInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/{itemId}")
    public ApiResponse<InventoryResponse> get(@PathVariable Long itemId) {
        return ApiResponse.ok(inventoryService.getForUser(itemId));
    }
}
