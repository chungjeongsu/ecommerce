package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.DeleteOptionValueCommand;
import com.ecommerce.project.product.internal.application.result.DeleteOptionValueResult;

public interface DeleteOptionValueUseCase {
    DeleteOptionValueResult execute(DeleteOptionValueCommand command);
}
