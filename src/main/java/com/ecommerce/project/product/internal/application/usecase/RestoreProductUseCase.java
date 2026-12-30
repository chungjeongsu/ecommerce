package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.RestoreProductCommand;
import com.ecommerce.project.product.internal.application.result.RestoreProductResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface RestoreProductUseCase {
    RestoreProductResult execute(@NotNull @Valid RestoreProductCommand command);
}
