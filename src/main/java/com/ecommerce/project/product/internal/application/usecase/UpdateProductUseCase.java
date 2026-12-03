package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.UpdateProductCommand;
import com.ecommerce.project.product.internal.application.result.UpdateProductResult;

public interface UpdateProductUseCase {

    UpdateProductResult execute(UpdateProductCommand command);
}
