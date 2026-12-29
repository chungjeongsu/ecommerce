package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.application.result.LoginUserResult;
public interface LoginUserUseCase { LoginUserResult execute(@jakarta.validation.Valid @jakarta.validation.constraints.NotNull LoginUserCommand command); }
