package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.AddVariantResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;

public record AddVariantRes(Long variantId, Long productId, int price, VariantStatus status) {
    public static AddVariantRes from(final AddVariantResult result) {
        return new AddVariantRes(result.variantId(), result.productId(), result.price(), result.status());
    }
}
