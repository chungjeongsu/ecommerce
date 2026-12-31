package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.PaymentProcessingResult;
import com.ecommerce.project.payment.internal.application.result.RecoverPaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Slf4j
@Service
@Validated
@RequiredArgsConstructor
public class RecoverPaymentUseCaseFacade implements RecoverPaymentUseCase {

    private final RecoverPaymentUseCaseImpl paymentUseCaseImpl;
    private final ApprovePaymentUseCaseImpl approvePaymentUseCaseImpl;
    private final PgClient pgClient;

    @Override
    public RecoverPaymentResult execute(final RecoverPaymentCommand command) {
        var snapshot = paymentUseCaseImpl.prepare(command.paymentId());
        if (!snapshot.recoverable()) {
            return new RecoverPaymentResult(command.paymentId(), snapshot.status());
        }
        var processing = snapshot.processing();
        PgPaymentRes pg = findPgResult(processing);
        var latestSnapshot = paymentUseCaseImpl.prepare(command.paymentId());
        if (paymentUseCaseImpl.shouldRetry(latestSnapshot, pg)) {
            pg = retryApproval(processing);
        }
        try {
            var result = pg == null ? approvePaymentUseCaseImpl.markUnknown(processing) : approvePaymentUseCaseImpl.applyResult(processing, pg);
            return new RecoverPaymentResult(result.paymentId(), result.status());
        } catch (RuntimeException ex) {
            String stage = Arrays.stream(ex.getSuppressed())
                    .filter(ApprovePaymentUseCaseImpl.FailureStage.class::isInstance)
                    .map(Throwable::getMessage).findFirst().orElse("applyResult");
            log.error("결제 복구 반영 실패 paymentId={} orderId={} pgOrderId={} pgPaymentKey={} pgStatus={} stage={}",
                    processing.paymentId(), processing.orderId(), processing.pgOrderId(), processing.pgPaymentKey(), pg == null ? null : pg.status(), stage, ex);
            throw ex;
        }
    }

    private PgPaymentRes findPgResult(final PaymentProcessingResult processing) {
        try {
            return pgClient.findByPaymentKey(processing.pgPaymentKey());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private PgPaymentRes retryApproval(final PaymentProcessingResult processing) {
        try {
            return pgClient.approve(new PgApprovalReq(processing.pgPaymentKey(),
                    processing.pgOrderId(), processing.amount(), processing.approvalIdempotencyKey()));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
