package com.ecommerce.project.order.internal.presentation.response;

import com.ecommerce.project.order.internal.application.result.CancelOrderResult;
import java.util.UUID;

public record CancelOrderRes(
        UUID orderCode,
        String status
) {

    public static CancelOrderRes from(final CancelOrderResult result) {
        return new CancelOrderRes(result.orderCode(), result.status().name());
    }
}
