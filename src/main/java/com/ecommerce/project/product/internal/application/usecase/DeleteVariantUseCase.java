package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;

public interface DeleteVariantUseCase {
    DeleteVariantResult execute(DeleteVariantCommand command);
}
