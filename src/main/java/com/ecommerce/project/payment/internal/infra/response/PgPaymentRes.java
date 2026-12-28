package com.ecommerce.project.payment.internal.infra.response;

public record PgPaymentRes(String pgPaymentKey, String pgOrderId, long amount, Status status, String rawStatus) {
    public enum Status {
        SUCCESS, FINAL_FAILURE, EXPIRED, IN_PROGRESS, UNKNOWN
    }
}
