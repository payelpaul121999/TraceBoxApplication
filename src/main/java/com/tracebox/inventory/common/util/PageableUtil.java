package com.tracebox.inventory.common.util;

import com.tracebox.inventory.common.exception.InvalidRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Builds a safe Pageable from raw query parameters. Sorting is restricted to a per-endpoint
 * whitelist so clients can never sort by sensitive or non-existent properties.
 */
public final class PageableUtil {

    public static final int MAX_PAGE_SIZE = 100;

    private PageableUtil() { }

    public static Pageable of(int page, int size, String sortBy, String direction,
                              Set<String> allowedSortFields, String defaultSortField) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        String field = (sortBy == null || sortBy.isBlank()) ? defaultSortField : sortBy.trim();
        if (!allowedSortFields.contains(field)) {
            throw new InvalidRequestException(
                    "Invalid sort field '" + field + "'. Allowed: " + String.join(", ", allowedSortFields));
        }

        Sort.Direction dir;
        if (direction == null || direction.isBlank()) {
            dir = Sort.Direction.DESC;
        } else if (direction.equalsIgnoreCase("asc")) {
            dir = Sort.Direction.ASC;
        } else if (direction.equalsIgnoreCase("desc")) {
            dir = Sort.Direction.DESC;
        } else {
            throw new InvalidRequestException("Sort direction must be 'asc' or 'desc'");
        }
        return PageRequest.of(safePage, safeSize, Sort.by(dir, field));
    }
}
