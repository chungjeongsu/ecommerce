package com.ecommerce.project.order.internal.application.result;

import com.ecommerce.project.order.internal.domain.OrderStatus;
import java.util.UUID;

public record CancelOrderResult(
        UUID orderCode,
        OrderStatus status
) {
}
