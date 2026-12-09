package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ChangeVariantStatusReq(
        @NotNull(message = "sellerId는 필수입니다.")
        @Positive(message = "sellerId는 양수여야 합니다.")
        Long sellerId,
        @NotNull(message = "status는 필수입니다.")
        VariantStatus status
) {

    public ChangeVariantStatusCommand toCommand(final Long variantId) {
        return new ChangeVariantStatusCommand(sellerId, variantId, status);
    }
}
