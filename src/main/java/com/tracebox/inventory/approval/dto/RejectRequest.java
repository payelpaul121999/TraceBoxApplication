package com.tracebox.inventory.approval.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectRequest(
        @NotBlank(message = "Rejection reason is required")
        @Size(max = 500, message = "Rejection reason must be at most 500 characters") String reason,

        @Size(max = 500, message = "Comments must be at most 500 characters") String comments) {
}
