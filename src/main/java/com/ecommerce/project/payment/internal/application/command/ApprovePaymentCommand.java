package com.ecommerce.project.payment.internal.application.command;

public record ApprovePaymentCommand(Long paymentId, Long buyerId, String pgPaymentKey) {}
