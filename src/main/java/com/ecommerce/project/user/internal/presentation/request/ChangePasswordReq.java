package com.ecommerce.project.user.internal.presentation.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordReq(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 7, max = 8) String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordReq[credentials=REDACTED]";
    }
}
