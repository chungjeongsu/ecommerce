package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.RenameOptionResult;

public record RenameOptionRes(Long optionId, String name) {
    public static RenameOptionRes from(final RenameOptionResult result) {
        return new RenameOptionRes(result.optionId(), result.name());
    }
}
