package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.application.result.RegisterUserResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
public interface RegisterUserUseCase {
    RegisterUserResult execute(@NotNull @Valid RegisterUserCommand command);
}
