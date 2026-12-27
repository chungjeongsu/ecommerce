package com.ecommerce.project.payment.internal.application.command;

public record CreatePaymentCommand(Long buyerId, Long orderId, long amount) {}
