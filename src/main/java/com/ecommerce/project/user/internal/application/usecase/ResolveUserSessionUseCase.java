package com.ecommerce.project.user.internal.application.usecase;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.user.internal.application.result.ResolveUserSessionResult;
public interface ResolveUserSessionUseCase { ResolveUserSessionResult execute(@jakarta.validation.Valid @jakarta.validation.constraints.NotNull ResolveUserSessionCommand command); }
