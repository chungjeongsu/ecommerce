package com.ecommerce.project.user.internal.presentation.request;

import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordReq(
        @NotBlank String currentPassword,
        @NotBlank
        @Size(min = 7, max = 8) String newPassword
) {

    public ChangePasswordCommand toCommand(final Long userId) {
        return new ChangePasswordCommand(userId, currentPassword, newPassword);
    }

    @Override
    public String toString() {
        return "ChangePasswordReq[credentials=REDACTED]";
    }
}
