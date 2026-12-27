package com.ecommerce.project.payment.internal.application.command;

public record ExpirePaymentCommand(@jakarta.validation.constraints.NotNull Long paymentId) {}
