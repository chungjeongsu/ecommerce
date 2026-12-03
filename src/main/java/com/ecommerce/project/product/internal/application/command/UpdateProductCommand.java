package com.ecommerce.project.product.internal.application.command;

import org.openapitools.jackson.nullable.JsonNullable;

public record UpdateProductCommand(
        Long sellerId,
        Long productId,
        JsonNullable<String> name,
        JsonNullable<String> description
) {

    public UpdateProductCommand {
        name = name == null ? JsonNullable.undefined() : name;
        description = description == null ? JsonNullable.undefined() : description;
    }
}
