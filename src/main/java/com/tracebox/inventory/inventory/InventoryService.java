package com.tracebox.inventory.inventory;

import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.inventory.dto.InventoryResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryMapper inventoryMapper;

    public InventoryService(InventoryRepository inventoryRepository, InventoryMapper inventoryMapper) {
        this.inventoryRepository = inventoryRepository;
        this.inventoryMapper = inventoryMapper;
    }

    /** Current stock of an item as seen by a normal user. Inactive items are reported as not found. */
    @Transactional(readOnly = true)
    public InventoryResponse getForUser(Long itemId) {
        Inventory inventory = inventoryRepository.findByItemId(itemId)
                .orElseThrow(() -> ResourceNotFoundException.of("Item", itemId));
        if (!inventory.getItem().isActive()) {
            throw ResourceNotFoundException.of("Item", itemId);
        }
        return inventoryMapper.toResponse(inventory);
    }

    /** Admin: stock of every item (including inactive ones). */
    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> listAll(Pageable pageable) {
        return PageResponse.from(inventoryRepository.findAll(pageable).map(inventoryMapper::toResponse));
    }

    /** Admin: active items whose stock is at or below their minimum level. */
    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> listLowStock(Pageable pageable) {
        return PageResponse.from(inventoryRepository.findLowStock(pageable).map(inventoryMapper::toResponse));
    }
}
