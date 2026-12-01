package com.tracebox.inventory.transaction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockTransactionRepository extends JpaRepository<StockTransaction, Long> {

    @EntityGraph(attributePaths = {"item", "approvedBy"})
    Page<StockTransaction> findByItemId(Long itemId, Pageable pageable);

    boolean existsByRequestId(Long requestId);
}
