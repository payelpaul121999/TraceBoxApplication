package com.tracebox.inventory.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @EntityGraph(attributePaths = "item")
    Optional<Inventory> findByItemId(Long itemId);

    /**
     * SELECT ... FOR UPDATE on the inventory row. Concurrent approvals for the same item
     * queue here, so previous/new quantity and the negative-stock check are always computed
     * against the latest committed value.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventory i where i.item.id = :itemId")
    Optional<Inventory> findByItemIdForUpdate(@Param("itemId") Long itemId);

    @Override
    @EntityGraph(attributePaths = "item")
    Page<Inventory> findAll(Pageable pageable);

    /** Active items whose stock is at or below their minimum level. */
    @EntityGraph(attributePaths = "item")
    @Query("select i from Inventory i where i.item.active = true "
            + "and i.availableQuantity <= i.item.minStockLevel")
    Page<Inventory> findLowStock(Pageable pageable);

    /** One query for a whole page of items (avoids N+1 when listing items with their stock). */
    List<Inventory> findByItemIdIn(Collection<Long> itemIds);
}
