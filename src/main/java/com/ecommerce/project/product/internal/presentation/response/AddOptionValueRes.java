package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.AddOptionValueResult;

public record AddOptionValueRes(Long optionValueId, String name) {
    public static AddOptionValueRes from(final AddOptionValueResult result) {
        return new AddOptionValueRes(result.optionValueId(), result.name());
    }
}
