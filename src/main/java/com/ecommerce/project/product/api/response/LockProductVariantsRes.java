package com.ecommerce.project.product.api.response;

import java.util.List;

public record LockProductVariantsRes(List<VariantInfo> variants) {
    public LockProductVariantsRes { variants = List.copyOf(variants); }

    public record VariantInfo(Long variantId, Long productId, Long sellerId,
            boolean productDeleted, boolean variantDeleted, int unitPrice,
            String productName, List<OptionSelection> options) {
        public VariantInfo { options = List.copyOf(options); }
    }

    public record OptionSelection(String optionName, String optionValue) { }
}
