package com.ecommerce.project.inventory.api.request;

import java.util.List;

public record StartClosingInventoryReq(List<Long> variantIds) {
    public StartClosingInventoryReq {
        if (variantIds == null || variantIds.isEmpty()
                || variantIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Variant ID 목록이 올바르지 않습니다.");
        }
        variantIds = List.copyOf(variantIds);
    }

    public StartClosingInventoryReq(Long variantId) {
        this(java.util.Collections.singletonList(variantId));
    }
}
