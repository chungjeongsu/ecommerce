package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.RenameOptionValueCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RenameOptionValueReq(
        @NotNull @Positive Long sellerId,
        @NotBlank @Size(max = 10) String name
) {
    public RenameOptionValueCommand toCommand(final Long productId, final Long optionId, final Long valueId) {
        return new RenameOptionValueCommand(sellerId, productId, optionId, valueId, name);
    }
}
