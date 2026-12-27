package com.ecommerce.project.payment.internal.presentation.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RetryPaymentReq(@NotNull @Positive Long buyerId) {}
