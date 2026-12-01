package com.tracebox.inventory.approval.dto;

import jakarta.validation.constraints.Size;

/** The whole body is optional for approvals. */
public record ApproveRequest(
        @Size(max = 500, message = "Comments must be at most 500 characters") String comments) {
}
