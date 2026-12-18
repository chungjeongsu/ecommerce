package com.ecommerce.project.product.internal.application.result;

import java.util.List;

public record GetOrderableVariantResult(
        Long productId,
        Long variantId,
        String productName,
        int unitPrice,
        List<OptionSelection> options
) {
    public GetOrderableVariantResult {
        options = List.copyOf(options);
    }

    public record OptionSelection(String optionName, String valueName) {
    }
}
