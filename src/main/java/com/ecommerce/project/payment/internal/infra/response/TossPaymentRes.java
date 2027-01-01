package com.ecommerce.project.payment.internal.infra.response;

import tools.jackson.databind.JsonNode;

public record TossPaymentRes(String paymentKey, String orderId, JsonNode totalAmount, String status) {}
