package com.ecommerce.project.order.internal.presentation.response;

import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import java.util.UUID;

public record CreateOrderRes(
        UUID orderCode
) {

    public static CreateOrderRes from(final CreateOrderSuccessResult result) {
        return new CreateOrderRes(result.orderCode());
    }
}
