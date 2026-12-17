package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.AddOptionValueCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AddOptionValueReq(
        @NotNull @Positive Long sellerId,
        @NotBlank @Size(max = 10) String name
) {
    public AddOptionValueCommand toCommand(final Long productId, final Long optionId) {
        return new AddOptionValueCommand(sellerId, productId, optionId, name);
    }
}
