package com.ecommerce.project.order.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record GetPaymentOrderReq(@NotNull @Positive Long orderId) {}
