package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.AddVariantCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

public record AddVariantReq(
        @NotNull @Positive Long sellerId,
        @NotNull @PositiveOrZero Integer price,
        @NotNull List<@NotNull @Positive Long> optionValueIds
) {
    public AddVariantCommand toCommand(final Long productId) {
        return new AddVariantCommand(sellerId, productId, price, optionValueIds);
    }
}
