package com.ecommerce.project.product.api.response;

public record GetInventoryVariantRes(Long productId, Long sellerId, boolean productDeleted, boolean variantDeleted) {
}
