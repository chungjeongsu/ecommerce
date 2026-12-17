package com.ecommerce.project.product.api.response;

import java.util.List;

public record GetOrderableVariantRes(
        Long productId,
        Long variantId,
        String productName,
        int unitPrice,
        List<OptionSelection> options
) {
    public GetOrderableVariantRes {
        options = List.copyOf(options);
    }

    public record OptionSelection(String optionName, String valueName) {
    }
}
