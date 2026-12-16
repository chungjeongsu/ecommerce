package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.CreateProductCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateProductReq(
        @NotNull(message = "sellerId는 필수입니다.")
        @Positive(message = "sellerId는 양수여야 합니다.")
        Long sellerId,
        @NotBlank(message = "name은 필수입니다.")
        String name,
        String description
) {

    public CreateProductCommand toCommand() {
        return new CreateProductCommand(sellerId, name, description);
    }
}
