package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.GetCurrentUserCommand;
import com.ecommerce.project.user.internal.application.result.GetCurrentUserResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
public interface GetCurrentUserUseCase {
    GetCurrentUserResult execute(@NotNull @Valid GetCurrentUserCommand command);
}
