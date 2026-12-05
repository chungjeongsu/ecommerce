package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.UpdateVariantPriceCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateVariantPriceReq(
        @NotNull(message = "sellerId는 필수입니다.")
        @Positive(message = "sellerId는 양수여야 합니다.")
        Long sellerId,
        @NotNull(message = "price는 필수입니다.")
        @PositiveOrZero(message = "price는 0 이상이어야 합니다.")
        Integer price
) {

    public UpdateVariantPriceCommand toCommand(final Long variantId) {
        return new UpdateVariantPriceCommand(sellerId, variantId, price);
    }
}
