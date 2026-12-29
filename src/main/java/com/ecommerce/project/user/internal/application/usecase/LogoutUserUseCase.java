package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.LogoutUserCommand;
import com.ecommerce.project.user.internal.application.result.LogoutUserResult;
public interface LogoutUserUseCase {
 LogoutUserResult execute(@jakarta.validation.constraints.NotNull @jakarta.validation.Valid LogoutUserCommand command);
}
