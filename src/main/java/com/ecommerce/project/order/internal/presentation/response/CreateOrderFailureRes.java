package com.ecommerce.project.order.internal.presentation.response;

import com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult;
import java.util.List;

public record CreateOrderFailureRes(
        List<Shortage> shortages
) {

    public static CreateOrderFailureRes from(final CreateOrderFailureResult result) {
        return new CreateOrderFailureRes(result.shortages().stream().map(Shortage::from).toList());
    }

    public record Shortage(
            Long variantId,
            String displayName,
            int requestedQuantity,
            int availableQuantity
    ) {

        public static Shortage from(final CreateOrderFailureResult.Shortage shortage) {
            return new Shortage(
                    shortage.variantId(),
                    shortage.displayName(),
                    shortage.requestedQuantity(),
                    shortage.availableQuantity()
            );
        }
    }
}
