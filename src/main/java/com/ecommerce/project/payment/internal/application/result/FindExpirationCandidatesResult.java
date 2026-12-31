package com.ecommerce.project.payment.internal.application.result;

import java.util.List;

public record FindExpirationCandidatesResult(
        List<Long> paymentIds
) {
    public FindExpirationCandidatesResult {
        paymentIds = List.copyOf(paymentIds);
    }
}
