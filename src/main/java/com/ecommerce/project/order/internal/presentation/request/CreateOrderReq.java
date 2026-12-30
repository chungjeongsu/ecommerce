package com.ecommerce.project.order.internal.presentation.request;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record CreateOrderReq(@NotNull @Positive Long buyerId, @NotEmpty List<@NotNull @Valid Item> items) {
    public record Item(@NotNull @Positive Long variantId, @Min(1) @Max(100) int quantity, @NotNull @PositiveOrZero Long expectedUnitPrice) {}
}
