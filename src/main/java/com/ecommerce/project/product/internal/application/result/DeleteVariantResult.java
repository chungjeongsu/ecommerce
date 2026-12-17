package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.VariantStatus;

public record DeleteVariantResult(Long variantId, VariantStatus status) {
}
