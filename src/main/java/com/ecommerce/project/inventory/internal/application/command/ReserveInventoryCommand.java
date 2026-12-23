package com.ecommerce.project.inventory.internal.application.command;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ReserveInventoryCommand(
        @NotNull @Positive Long orderId,
        @NotEmpty List<@NotNull @Valid OrderItem> items
) {
    public ReserveInventoryCommand {
        if (items != null) {
            items = Collections.unmodifiableList(new ArrayList<>(items));
        }
    }

    public record OrderItem(
            @NotNull @Positive Long orderItemId,
            @NotNull @Positive Long variantId,
            @Positive int quantity
    ) {
    }
}
