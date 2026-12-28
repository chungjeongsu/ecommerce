package com.ecommerce.project.payment.internal.application.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RetryPaymentCommand(@NotNull @Positive Long buyerId, @NotNull @Positive Long paymentId) {}
