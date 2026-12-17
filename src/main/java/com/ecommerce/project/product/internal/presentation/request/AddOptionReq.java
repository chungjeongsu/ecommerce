package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.AddOptionCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AddOptionReq(
        @NotNull @Positive Long sellerId,
        @NotBlank @Size(max = 10) String name,
        @NotEmpty List<@NotBlank @Size(max = 10) String> values
) {
    public AddOptionCommand toCommand(final Long productId) {
        return new AddOptionCommand(sellerId, productId, name, values);
    }
}
