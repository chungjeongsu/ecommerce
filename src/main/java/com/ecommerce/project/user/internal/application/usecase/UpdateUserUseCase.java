package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import com.ecommerce.project.user.internal.application.result.UpdateUserResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
public interface UpdateUserUseCase {
    UpdateUserResult execute(@NotNull @Valid UpdateUserCommand command);
}
