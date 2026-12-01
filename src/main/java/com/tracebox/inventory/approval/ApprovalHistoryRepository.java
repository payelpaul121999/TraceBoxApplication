package com.tracebox.inventory.approval;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ApprovalHistoryRepository
        extends JpaRepository<ApprovalHistory, Long>, JpaSpecificationExecutor<ApprovalHistory> {

    @EntityGraph(attributePaths = {"request", "admin"})
    Optional<ApprovalHistory> findByRequestId(Long requestId);

    @Override
    @EntityGraph(attributePaths = {"request", "admin"})
    Page<ApprovalHistory> findAll(Specification<ApprovalHistory> spec, Pageable pageable);
}
