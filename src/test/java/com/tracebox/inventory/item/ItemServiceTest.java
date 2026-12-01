package com.tracebox.inventory.item;

import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.exception.DuplicateResourceException;
import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.inventory.Inventory;
import com.tracebox.inventory.inventory.InventoryRepository;
import com.tracebox.inventory.item.dto.ItemCreateRequest;
import com.tracebox.inventory.item.dto.ItemResponse;
import com.tracebox.inventory.item.dto.ItemUpdateRequest;
import com.tracebox.inventory.support.TestData;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

    @Mock ItemRepository itemRepository;
    @Mock InventoryRepository inventoryRepository;
    @Mock UserRepository userRepository;

    ItemService service;
    User admin;

    @BeforeEach
    void setUp() {
        service = new ItemService(itemRepository, inventoryRepository, userRepository, new ItemMapper());
        admin = TestData.user(1L, RoleName.ADMIN, "admin@test.com");
    }

    private ItemCreateRequest createRequest(String sku, Integer initialQuantity) {
        return new ItemCreateRequest("Laptop", sku, "desc", "Electronics", "pcs", 5, initialQuantity);
    }

    @Test
    void create_normalizesSkuAndCreatesInventoryWithOpeningBalance() {
        when(itemRepository.existsBySku("LAP-001")).thenReturn(false);
        when(userRepository.getReferenceById(1L)).thenReturn(admin);
        when(itemRepository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

        ItemResponse response = service.create(createRequest("lap-001", 20), 1L);

        assertThat(response.sku()).isEqualTo("LAP-001");
        assertThat(response.availableQuantity()).isEqualTo(20);
        assertThat(response.active()).isTrue();
        ArgumentCaptor<Inventory> inventory = ArgumentCaptor.forClass(Inventory.class);
        verify(inventoryRepository).save(inventory.capture());
        assertThat(inventory.getValue().getAvailableQuantity()).isEqualTo(20);
    }

    @Test
    void create_withoutInitialQuantity_startsAtZero() {
        when(itemRepository.existsBySku("LAP-002")).thenReturn(false);
        when(userRepository.getReferenceById(1L)).thenReturn(admin);
        when(itemRepository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

        ItemResponse response = service.create(createRequest("LAP-002", null), 1L);

        assertThat(response.availableQuantity()).isZero();
    }

    @Test
    void create_rejectsDuplicateSku_caseInsensitively() {
        when(itemRepository.existsBySku("LAP-001")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createRequest("lap-001", 1), 1L))
                .isInstanceOf(DuplicateResourceException.class);
        verify(itemRepository, never()).save(any());
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void update_rejectsSkuUsedByAnotherItem() {
        Item item = TestData.item(7L, "OLD-1", admin);
        when(itemRepository.findById(7L)).thenReturn(Optional.of(item));
        when(itemRepository.existsBySkuAndIdNot("TAKEN-1", 7L)).thenReturn(true);

        var request = new ItemUpdateRequest("Laptop", "taken-1", null, "Electronics", "pcs", 5, null);

        assertThatThrownBy(() -> service.update(7L, request)).isInstanceOf(DuplicateResourceException.class);
        assertThat(item.getSku()).isEqualTo("OLD-1");
    }

    @Test
    void update_changesFieldsAndCanReactivate() {
        Item item = TestData.item(7L, "OLD-1", admin);
        item.setActive(false);
        when(itemRepository.findById(7L)).thenReturn(Optional.of(item));
        when(itemRepository.existsBySkuAndIdNot("NEW-1", 7L)).thenReturn(false);
        when(itemRepository.saveAndFlush(item)).thenReturn(item);
        when(inventoryRepository.findByItemId(7L)).thenReturn(Optional.of(new Inventory(item, 12)));

        var request = new ItemUpdateRequest("Gaming Laptop", "new-1", "  ", "Computers", "unit", 9, true);
        ItemResponse response = service.update(7L, request);

        assertThat(response.itemName()).isEqualTo("Gaming Laptop");
        assertThat(response.sku()).isEqualTo("NEW-1");
        assertThat(response.description()).isNull();
        assertThat(response.minStockLevel()).isEqualTo(9);
        assertThat(response.active()).isTrue();
        assertThat(response.availableQuantity()).isEqualTo(12);
    }

    @Test
    void deactivate_isSoftDeleteAndIdempotent() {
        Item item = TestData.item(7L, "LAP-1", admin);
        when(itemRepository.findById(7L)).thenReturn(Optional.of(item));

        service.deactivate(7L);
        service.deactivate(7L);

        assertThat(item.isActive()).isFalse();
        verify(itemRepository).save(item);          // saved once, second call is a no-op
        verify(itemRepository, never()).delete(any());
    }

    @Test
    void get_unknownItem_isNotFound() {
        when(itemRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
