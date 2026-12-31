package com.ecommerce.project.payment.internal.presentation.scheduler;

import com.ecommerce.project.payment.internal.application.command.FindRecoveryCandidatesCommand;
import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.FindRecoveryCandidatesUseCase;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.config.PaymentProperties;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RecoverPaymentScheduler {

    private final RecoverPaymentUseCase recoverPaymentUseCase;
    private final FindRecoveryCandidatesUseCase findRecoveryCandidatesUseCase;
    private final PaymentProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "#{@paymentRecoveryInterval.toMillis()}")
    public void recover() {
        if (!properties.enabled()) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock).minus(properties.stalledAfter());
        long cursor = 0L;
        while (true) {
            List<Long> paymentIds = findRecoveryCandidatesUseCase.execute(
                    new FindRecoveryCandidatesCommand(cursor, cutoff, properties.batchSize())
            ).paymentIds();
            if (paymentIds.isEmpty()) {
                return;
            }
            for (Long paymentId : paymentIds) {
                try {
                    recoverPaymentUseCase.execute(new RecoverPaymentCommand(paymentId));
                } catch (RuntimeException exception) {
                    log.error("결제 복구 실패 paymentId={}", paymentId, exception);
                }
            }
            cursor = paymentIds.getLast();
        }
    }
}
