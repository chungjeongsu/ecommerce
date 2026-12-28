package com.ecommerce.project.order.internal.presentation.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CancelOrderReq(@NotNull @Positive Long buyerId) {}
