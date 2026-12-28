package com.ecommerce.project.payment.api.response;

public record PrepareOrderTerminationRes(boolean allowed, BlockingReason blockingReason) {
    public enum BlockingReason { PG_RESULT_REQUIRED, PAYMENT_SUCCESS_REQUIRES_APPLICATION }
}
