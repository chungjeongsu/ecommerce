package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.GetOrderableVariantCommand;
import com.ecommerce.project.product.internal.application.result.GetOrderableVariantResult;

public interface GetOrderableVariantUseCase {
    GetOrderableVariantResult execute(GetOrderableVariantCommand command);
}
