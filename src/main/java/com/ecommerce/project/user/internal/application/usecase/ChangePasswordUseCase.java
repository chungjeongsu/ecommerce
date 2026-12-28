package com.ecommerce.project.user.internal.application.usecase;

import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import com.ecommerce.project.user.internal.application.result.ChangePasswordResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface ChangePasswordUseCase {
    ChangePasswordResult execute(@NotNull @Valid ChangePasswordCommand command);
}
