package com.ecommerce.project.product.internal.application.command;

import com.ecommerce.project.product.internal.domain.VariantStatus;

public record ChangeVariantStatusCommand(
        Long sellerId,
        Long variantId,
        VariantStatus status
) {
}
