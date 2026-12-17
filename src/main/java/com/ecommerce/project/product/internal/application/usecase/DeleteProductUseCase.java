package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.application.result.DeleteProductResult;

public interface DeleteProductUseCase {
    DeleteProductResult execute(DeleteProductCommand command);
}
