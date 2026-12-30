package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.RestoreVariantResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;

public record RestoreVariantRes(Long variantId, VariantStatus status) {
    public static RestoreVariantRes from(final RestoreVariantResult result) {
        return new RestoreVariantRes(result.variantId(), result.status());
    }
}
