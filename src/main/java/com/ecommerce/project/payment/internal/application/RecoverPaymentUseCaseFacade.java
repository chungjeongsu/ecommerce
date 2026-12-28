package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.RecoverPaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Slf4j
@Service
@Validated
@RequiredArgsConstructor
public class RecoverPaymentUseCaseFacade implements RecoverPaymentUseCase {
    private final RecoverPaymentUseCaseImpl impl;
    private final ApprovePaymentUseCaseImpl approval;
    private final PgClient pgClient;

    @Override
    public RecoverPaymentResult execute(RecoverPaymentCommand command) {
        var snapshot = impl.prepare(command.paymentId());
        if (!snapshot.recoverable()) return new RecoverPaymentResult(command.paymentId(), snapshot.status());
        var p = snapshot.processing();
        PgPaymentRes pg;
        try { pg = pgClient.findByPaymentKey(p.pgPaymentKey()); }
        catch (RuntimeException ex) { pg = null; }
        if (impl.shouldRetry(impl.prepare(command.paymentId()), pg)) {
            try {
                pg = pgClient.approve(new PgApprovalReq(p.pgPaymentKey(), p.pgOrderId(), p.amount(), p.approvalIdempotencyKey()));
            } catch (RuntimeException ex) { pg = null; }
        }
        try {
            var result = pg == null ? approval.markUnknown(p) : approval.applyResult(p, pg);
            return new RecoverPaymentResult(result.paymentId(), result.status());
        } catch (RuntimeException ex) {
            String stage = java.util.Arrays.stream(ex.getSuppressed())
                    .filter(ApprovePaymentUseCaseImpl.FailureStage.class::isInstance)
                    .map(Throwable::getMessage).findFirst().orElse("applyResult");
            log.error("결제 복구 반영 실패 paymentId={} orderId={} pgOrderId={} pgPaymentKey={} pgStatus={} stage={}",
                    p.paymentId(), p.orderId(), p.pgOrderId(), p.pgPaymentKey(), pg == null ? null : pg.status(), stage, ex);
            throw ex;
        }
    }
}
