package com.ecommerce.project.payment.api.request;

import java.time.LocalDateTime;
import java.util.Objects;

public record PrepareOrderTerminationReq(Long orderId, Purpose purpose, LocalDateTime currentTime, LocalDateTime orderExpiresAt) {
    public enum Purpose { CANCEL, EXPIRE }

    public PrepareOrderTerminationReq {
        Objects.requireNonNull(orderId, "orderId");
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(currentTime, "currentTime");
        Objects.requireNonNull(orderExpiresAt, "orderExpiresAt");
    }
}
