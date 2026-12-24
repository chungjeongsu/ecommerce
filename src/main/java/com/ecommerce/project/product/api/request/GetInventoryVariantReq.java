package com.ecommerce.project.product.api.request;

import jakarta.validation.constraints.NotNull;

public record GetInventoryVariantReq(@NotNull Long variantId) {
}
