package com.tracebox.inventory.common.util;

/** Shared regular expressions for Jakarta Validation annotations (must be compile-time constants). */
public final class ValidationPatterns {

    private ValidationPatterns() { }

    /** 8-72 chars (BCrypt ignores bytes past 72), at least one letter and one digit. */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";
    public static final String PASSWORD_MESSAGE =
            "Password must be 8-72 characters and contain at least one letter and one digit";

    /** Optional leading +, 7-15 digits (E.164 style). */
    public static final String PHONE = "^\\+?[0-9]{7,15}$";
    public static final String PHONE_MESSAGE = "Phone must contain 7-15 digits, optionally starting with +";

    public static final String SKU = "^[A-Za-z0-9._-]+$";
    public static final String SKU_MESSAGE = "SKU may contain only letters, digits, '.', '_' and '-'";

    public static final String QR_TOKEN = "^QR-[A-Za-z0-9]+$";
    public static final String QR_TOKEN_MESSAGE = "Invalid QR token format";
}
