package com.tracebox.inventory.common.util;

import com.tracebox.inventory.common.exception.InvalidRequestException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Converts inclusive calendar-date filters (?from=2026-01-01&to=2026-01-31) into the half-open
 * Instant range [fromStart, toEndExclusive) used by the specifications. Days are UTC days.
 */
public final class DateRangeUtil {

    private DateRangeUtil() { }

    public static void validate(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidRequestException("'from' date must not be after 'to' date");
        }
    }

    public static Instant startInclusive(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public static Instant endExclusive(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
