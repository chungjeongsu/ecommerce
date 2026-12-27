package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ExpirePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.ExpirePaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Slf4j
@Service
@Validated
@RequiredArgsConstructor
public class ExpirePaymentUseCaseFacade implements ExpirePaymentUseCase {
    private final ExpirePaymentUseCaseImpl impl;
    private final ApprovePaymentUseCaseImpl approval;
    private final PgClient pgClient;

    @Override
    public ExpirePaymentResult execute(ExpirePaymentCommand command) {
        var snapshot = impl.prepare(command.paymentId());
        if (!snapshot.queryPg()) return new ExpirePaymentResult(command.paymentId(), snapshot.status());
        var p = snapshot.processing();
        PgPaymentRes pg;
        try { pg = pgClient.findByPaymentKey(p.pgPaymentKey()); }
        catch (RuntimeException ex) { return new ExpirePaymentResult(command.paymentId(), snapshot.status()); }
        if (pg == null || pg.status() == PgPaymentRes.Status.UNKNOWN || pg.status() == PgPaymentRes.Status.IN_PROGRESS) return new ExpirePaymentResult(command.paymentId(), snapshot.status());
        try {
            var result = approval.applyResult(p, pg);
            return new ExpirePaymentResult(result.paymentId(), result.status());
        } catch (RuntimeException ex) {
            String stage = java.util.Arrays.stream(ex.getSuppressed())
                    .filter(ApprovePaymentUseCaseImpl.FailureStage.class::isInstance)
                    .map(Throwable::getMessage).findFirst().orElse("applyResult");
            log.error("결제 만료 반영 실패 paymentId={} orderId={} pgOrderId={} pgPaymentKey={} pgStatus={} stage={}",
                    p.paymentId(), p.orderId(), p.pgOrderId(), p.pgPaymentKey(), pg.status(), stage, ex);
            throw ex;
        }
    }
}
