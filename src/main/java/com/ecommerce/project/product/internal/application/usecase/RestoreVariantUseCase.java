package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.RestoreVariantCommand;
import com.ecommerce.project.product.internal.application.result.RestoreVariantResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface RestoreVariantUseCase {
    RestoreVariantResult execute(@NotNull @Valid RestoreVariantCommand command);
}
