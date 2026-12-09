package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;

public record ChangeVariantStatusRes(
        Long variantId,
        VariantStatus status
) {

    public static ChangeVariantStatusRes from(final ChangeVariantStatusResult result) {
        return new ChangeVariantStatusRes(result.variantId(), result.status());
    }
}
