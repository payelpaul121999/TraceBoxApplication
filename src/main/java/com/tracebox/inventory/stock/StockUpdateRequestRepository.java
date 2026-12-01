package com.tracebox.inventory.stock;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockUpdateRequestRepository
        extends JpaRepository<StockUpdateRequest, Long>, JpaSpecificationExecutor<StockUpdateRequest> {

    /**
     * Locks the request row first. The second of two simultaneous approvals blocks here,
     * then sees status != PENDING and is rejected. Lock order is always request -> inventory,
     * which avoids deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from StockUpdateRequest r where r.id = :id")
    Optional<StockUpdateRequest> findByIdForUpdate(@Param("id") Long id);

    /** Ownership-checked lookup: a user can never load another user's request. */
    @EntityGraph(attributePaths = {"item", "user"})
    Optional<StockUpdateRequest> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"item", "user", "reviewedBy"})
    Optional<StockUpdateRequest> findWithDetailsById(Long id);

    @Override
    @EntityGraph(attributePaths = {"item", "user"})
    Page<StockUpdateRequest> findAll(Specification<StockUpdateRequest> spec, Pageable pageable);
}
