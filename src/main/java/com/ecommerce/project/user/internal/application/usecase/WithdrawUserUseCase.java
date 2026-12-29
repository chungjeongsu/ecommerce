package com.ecommerce.project.user.internal.application.usecase;

import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.application.result.WithdrawUserResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface WithdrawUserUseCase {
    WithdrawUserResult execute(@NotNull @Valid WithdrawUserCommand command);
}
