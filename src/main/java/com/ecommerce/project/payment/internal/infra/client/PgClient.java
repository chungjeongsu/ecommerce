package com.ecommerce.project.payment.internal.infra.client;

import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;

public interface PgClient {
    PgPaymentRes approve(PgApprovalReq request);

    PgPaymentRes findByPaymentKey(String pgPaymentKey);

    PgPaymentRes findByOrderId(String pgOrderId);
}
