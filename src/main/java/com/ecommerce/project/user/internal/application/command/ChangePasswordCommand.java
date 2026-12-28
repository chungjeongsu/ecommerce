package com.ecommerce.project.user.internal.application.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangePasswordCommand(
        @NotNull Long userId,
        @NotNull String currentPassword,
        @NotNull @Size(min = 7, max = 8) String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordCommand[userId=" + userId + ", currentPassword=[REDACTED], newPassword=[REDACTED]]";
    }
}
