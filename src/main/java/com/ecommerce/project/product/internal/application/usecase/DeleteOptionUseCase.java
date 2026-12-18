package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.DeleteOptionCommand;
import com.ecommerce.project.product.internal.application.result.DeleteOptionResult;

public interface DeleteOptionUseCase {
    DeleteOptionResult execute(DeleteOptionCommand command);
}
