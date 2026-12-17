package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;

public record DeleteVariantRes(Long variantId, VariantStatus status) {
    public static DeleteVariantRes from(final DeleteVariantResult result) {
        return new DeleteVariantRes(result.variantId(), result.status());
    }
}
