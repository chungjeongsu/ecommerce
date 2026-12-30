package com.ecommerce.project.product.api.request;

import java.util.List;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LockProductVariantsReq(@NotEmpty List<@NotNull @Positive Long> variantIds) {
    public LockProductVariantsReq {
        if (variantIds != null) variantIds = List.copyOf(variantIds);
    }
}
