package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.AddOptionResult;
import java.util.List;

public record AddOptionRes(Long optionId, String name, List<Value> values) {
    public record Value(Long optionValueId, String name) {
    }

    public static AddOptionRes from(final AddOptionResult result) {
        return new AddOptionRes(result.optionId(), result.name(), result.values().stream()
                .map(value -> new Value(value.optionValueId(), value.name())).toList());
    }
}
