package com.ecommerce.project.payment.internal.presentation.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record CreatePaymentReq(@NotNull @Positive Long buyerId, @NotNull @Positive Long orderId,
                               @NotNull @PositiveOrZero Long amount) {}
