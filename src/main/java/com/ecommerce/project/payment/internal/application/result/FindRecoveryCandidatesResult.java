package com.ecommerce.project.payment.internal.application.result;

import java.util.List;

public record FindRecoveryCandidatesResult(
        List<Long> paymentIds
) {
    public FindRecoveryCandidatesResult {
        paymentIds = List.copyOf(paymentIds);
    }
}
