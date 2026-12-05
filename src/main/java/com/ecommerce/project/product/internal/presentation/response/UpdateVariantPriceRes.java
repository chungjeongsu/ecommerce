package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;

public record UpdateVariantPriceRes(
        Long variantId,
        int price,
        VariantStatus status
) {

    public static UpdateVariantPriceRes from(final UpdateVariantPriceResult result) {
        return new UpdateVariantPriceRes(result.variantId(), result.price(), result.status());
    }
}
