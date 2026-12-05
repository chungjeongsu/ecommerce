package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.VariantStatus;

public record UpdateVariantPriceResult(
        Long variantId,
        int price,
        VariantStatus status
) {
}
