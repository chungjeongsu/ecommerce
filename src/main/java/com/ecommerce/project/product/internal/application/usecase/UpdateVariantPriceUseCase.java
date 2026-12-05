package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.UpdateVariantPriceCommand;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;

public interface UpdateVariantPriceUseCase {

    UpdateVariantPriceResult execute(UpdateVariantPriceCommand command);
}
