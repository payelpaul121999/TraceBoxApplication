package com.tracebox.inventory.approval;

import com.tracebox.inventory.common.enums.ApprovalAction;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class ApprovalHistorySpecifications {

    private ApprovalHistorySpecifications() { }

    /** All arguments optional. from is inclusive, to is exclusive. */
    public static Specification<ApprovalHistory> filter(ApprovalAction action, Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
