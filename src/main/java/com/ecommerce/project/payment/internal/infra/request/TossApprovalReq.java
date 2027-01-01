package com.ecommerce.project.payment.internal.infra.request;

public record TossApprovalReq(String paymentKey, String orderId, long amount) {}
