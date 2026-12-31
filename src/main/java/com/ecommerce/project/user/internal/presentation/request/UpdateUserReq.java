package com.ecommerce.project.user.internal.presentation.request;

import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import jakarta.validation.constraints.NotBlank;

public record UpdateUserReq(
        @NotBlank String name
) {

    public UpdateUserCommand toCommand(final Long userId) {
        return new UpdateUserCommand(userId, name);
    }
}
