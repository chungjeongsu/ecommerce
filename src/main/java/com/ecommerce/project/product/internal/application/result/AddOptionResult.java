package com.ecommerce.project.product.internal.application.result;

import java.util.List;

public record AddOptionResult(Long optionId, String name, List<Value> values) {
    public record Value(Long optionValueId, String name) {
    }
}
