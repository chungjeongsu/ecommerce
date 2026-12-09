package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;

public interface ChangeVariantStatusUseCase {

    ChangeVariantStatusResult execute(ChangeVariantStatusCommand command);
}
