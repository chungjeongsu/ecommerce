package com.ecommerce.project.order.internal.presentation.request;

import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

public record CreateOrderReq(
        @NotNull
        @Positive
        Long buyerId,
        @NotEmpty
        List<@NotNull @Valid Item> items
) {

    public CreateOrderCommand toCommand() {
        return new CreateOrderCommand(
                buyerId,
                items.stream().map(Item::toCommand).toList()
        );
    }

    public record Item(
            @NotNull
            @Positive
            Long variantId,
            @Min(1)
            @Max(100)
            int quantity,
            @NotNull
            @PositiveOrZero
            Long expectedUnitPrice
    ) {

        public CreateOrderCommand.Item toCommand() {
            return new CreateOrderCommand.Item(variantId, quantity, expectedUnitPrice);
        }
    }
}
