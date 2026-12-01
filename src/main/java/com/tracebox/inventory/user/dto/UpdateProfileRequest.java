package com.tracebox.inventory.user.dto;

import com.tracebox.inventory.common.util.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

/** PUT semantics: name is required; a null phone or profileImage clears the stored value. */
public record UpdateProfileRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters") String name,

        @Pattern(regexp = ValidationPatterns.PHONE, message = ValidationPatterns.PHONE_MESSAGE) String phone,

        @URL(message = "Profile image must be a valid URL")
        @Size(max = 500, message = "Profile image URL must be at most 500 characters") String profileImage) {
}
