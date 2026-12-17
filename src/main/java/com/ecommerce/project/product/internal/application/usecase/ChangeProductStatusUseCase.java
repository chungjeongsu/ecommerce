package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;

public interface ChangeProductStatusUseCase {
    ChangeProductStatusResult execute(ChangeProductStatusCommand command);
}
