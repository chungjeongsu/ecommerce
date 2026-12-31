package com.ecommerce.project.order.internal.application.result;

import java.util.UUID;

public record CreateOrderSuccessResult(
        Long orderId,
        UUID orderCode
) implements CreateOrderResult {
}
