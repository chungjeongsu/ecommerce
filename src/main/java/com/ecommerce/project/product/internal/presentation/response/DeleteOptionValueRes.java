package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.DeleteOptionValueResult;

public record DeleteOptionValueRes(Long optionValueId) {
    public static DeleteOptionValueRes from(final DeleteOptionValueResult result) {
        return new DeleteOptionValueRes(result.optionValueId());
    }
}
