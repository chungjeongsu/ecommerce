package com.ecommerce.project.payment.internal.application.command;

import jakarta.validation.constraints.NotNull;

public record RecoverPaymentCommand(@NotNull Long paymentId) {}
