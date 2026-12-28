package com.ecommerce.project.payment.internal.infra.request;

public record PgApprovalReq(String pgPaymentKey, String pgOrderId, long amount, String idempotencyKey) {}
