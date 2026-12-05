package com.ecommerce.project.product.internal.application.command;

public record UpdateVariantPriceCommand(
        Long sellerId,
        Long variantId,
        Integer price
) {
}
