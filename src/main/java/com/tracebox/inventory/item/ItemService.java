package com.tracebox.inventory.item;

import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.item.dto.ItemCreateRequest;
import com.tracebox.inventory.item.dto.ItemResponse;
import com.tracebox.inventory.item.dto.ItemUpdateRequest;
import com.tracebox.inventory.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ItemService {

    private final ItemRepository itemRepository;
    private final InventoryRepository inventoryRepository;
    private final UserRepository userRepository;
    private final ItemMapper itemMapper;

    public ItemService(ItemRepository itemRepository,
                       InventoryRepository inventoryRepository,
                       UserRepository userRepository,
                       ItemMapper itemMapper) {
        this.itemRepository = itemRepository;
        this.inventoryRepository = inventoryRepository;
        this.userRepository = userRepository;
        this.itemMapper = itemMapper;
    }

    /** Creates the item and its single inventory row (opening balance = initialQuantity or 0). */
    @Transactional
    public ItemResponse create(ItemCreateRequest request, Long adminId) {
        String sku = ItemMapper.normalizeSku(request.sku());
        if (itemRepository.existsBySku(sku)) {
            throw new DuplicateResourceException("SKU '" + sku + "' already exists");
        }
        Item item = itemRepository.save(itemMapper.toEntity(request, userRepository.getReferenceById(adminId)));
        int openingQuantity = request.initialQuantity() == null ? 0 : request.initialQuantity();
        inventoryRepository.save(new Inventory(item, openingQuantity));
        return itemMapper.toResponse(item, openingQuantity);
    }

    @Transactional(readOnly = true)
    public ItemResponse get(Long id) {
        Item item = findItem(id);
        int quantity = inventoryRepository.findByItemId(id).map(Inventory::getAvailableQuantity).orElse(0);
        return itemMapper.toResponse(item, quantity);
    }

    /** Text search (name or SKU), category and active filters are all optional. */
    @Transactional(readOnly = true)
    public PageResponse<ItemResponse> search(String q, String category, Boolean active, Pageable pageable) {
        Page<Item> page = itemRepository.findAll(ItemSpecifications.filter(q, category, active), pageable);

        List<Long> ids = page.getContent().stream().map(Item::getId).toList();
        Map<Long, Integer> quantities = ids.isEmpty()
                ? Map.of()
                : inventoryRepository.findByItemIdIn(ids).stream()
                        .collect(Collectors.toMap(i -> i.getItem().getId(), Inventory::getAvailableQuantity,
                                Math::max, java.util.HashMap::new));

        return PageResponse.from(page.map(item ->
                itemMapper.toResponse(item, quantities.getOrDefault(item.getId(), 0))));
    }

    /** Updates descriptive data only. Stock cannot be changed here. */
    @Transactional
    public ItemResponse update(Long id, ItemUpdateRequest request) {
        Item item = findItem(id);
        String newSku = ItemMapper.normalizeSku(request.sku());
        if (itemRepository.existsBySkuAndIdNot(newSku, id)) {
            throw new DuplicateResourceException("SKU '" + newSku + "' already exists");
        }
        itemMapper.applyUpdate(item, request);
        Item saved = itemRepository.saveAndFlush(item);   // flush so updatedAt is populated in the response
        int quantity = inventoryRepository.findByItemId(id).map(Inventory::getAvailableQuantity).orElse(0);
        return itemMapper.toResponse(saved, quantity);
    }

    /**
     * "Delete" is a soft delete: the item is deactivated so that history (requests, transactions,
     * QR codes) stays intact. Idempotent. An admin can re-activate via PUT with active=true.
     */
    @Transactional
    public void deactivate(Long id) {
        Item item = findItem(id);
        if (item.isActive()) {
            item.setActive(false);
            itemRepository.save(item);
        }
    }

    private Item findItem(Long id) {
        return itemRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Item", id));
    }
}
