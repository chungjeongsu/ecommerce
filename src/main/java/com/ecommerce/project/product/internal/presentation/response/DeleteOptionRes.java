package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.DeleteOptionResult;

public record DeleteOptionRes(Long optionId) {
    public static DeleteOptionRes from(final DeleteOptionResult result) {
        return new DeleteOptionRes(result.optionId());
    }
}
