package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.ApprovePaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovePaymentUseCaseFacade implements ApprovePaymentUseCase {
    private final ApprovePaymentUseCaseImpl impl;
    private final PgClient pgClient;
    public ApprovePaymentResult execute(ApprovePaymentCommand command) {
        var start = impl.startApproval(command);
        if (start.existing() != null) return start.existing();
        var p = start.processing();
        com.ecommerce.project.payment.internal.infra.response.PgPaymentRes pg;
        try { pg = pgClient.approve(new PgApprovalReq(p.pgPaymentKey(), p.pgOrderId(), p.amount(), p.approvalIdempotencyKey())); }
        catch (RuntimeException ex) { return impl.markUnknown(p); }
        try { return impl.applyResult(p, pg); }
        catch (RuntimeException ex) {
            String stage = java.util.Arrays.stream(ex.getSuppressed())
                    .filter(ApprovePaymentUseCaseImpl.FailureStage.class::isInstance)
                    .map(Throwable::getMessage).findFirst().orElse("applyResult");
            log.error("결과 반영 실패 paymentId={} orderId={} pgOrderId={} pgPaymentKey={} pgStatus={} stage={}", p.paymentId(), p.orderId(), p.pgOrderId(), p.pgPaymentKey(), pg == null ? null : pg.status(), stage);
            throw ex;
        }
    }
}
