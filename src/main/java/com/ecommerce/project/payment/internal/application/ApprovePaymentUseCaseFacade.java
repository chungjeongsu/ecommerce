package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.ApprovePaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovePaymentUseCaseFacade implements ApprovePaymentUseCase {

    private final ApprovePaymentUseCaseImpl paymentUseCaseImpl;
    private final PgClient pgClient;

    @Override
    public ApprovePaymentResult execute(final ApprovePaymentCommand command) {
        var start = paymentUseCaseImpl.startApproval(command);
        if (start.existing() != null) {
            return start.existing();
        }
        var processing = start.processing();
        PgPaymentRes pg;
        try {
            pg = pgClient.approve(new PgApprovalReq(processing.pgPaymentKey(),
                    processing.pgOrderId(), processing.amount(), processing.approvalIdempotencyKey()));
        } catch (RuntimeException ex) {
            return paymentUseCaseImpl.markUnknown(processing);
        }
        try {
            return paymentUseCaseImpl.applyResult(processing, pg);
        } catch (RuntimeException ex) {
            String stage = Arrays.stream(ex.getSuppressed())
                    .filter(ApprovePaymentUseCaseImpl.FailureStage.class::isInstance)
                    .map(Throwable::getMessage).findFirst().orElse("applyResult");
            log.error("결과 반영 실패 paymentId={} orderId={} pgOrderId={} pgPaymentKey={} pgStatus={} stage={}", processing.paymentId(), processing.orderId(), processing.pgOrderId(), processing.pgPaymentKey(), pg == null ? null : pg.status(), stage);
            throw ex;
        }
    }
}
