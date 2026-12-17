package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.RenameOptionValueResult;

public record RenameOptionValueRes(Long optionValueId, String name) {
    public static RenameOptionValueRes from(final RenameOptionValueResult result) {
        return new RenameOptionValueRes(result.optionValueId(), result.name());
    }
}
