package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.UpdateProductCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.openapitools.jackson.nullable.JsonNullable;

public record UpdateProductReq(
        @NotNull(message = "sellerId는 필수입니다.")
        @Positive(message = "sellerId는 양수여야 합니다.")
        Long sellerId,
        JsonNullable<String> name,
        JsonNullable<String> description
) {

    public UpdateProductReq {
        name = name == null ? JsonNullable.undefined() : name;
        description = description == null ? JsonNullable.undefined() : description;
    }

    public UpdateProductCommand toCommand(final Long productId) {
        return new UpdateProductCommand(sellerId, productId, name, description);
    }
}
