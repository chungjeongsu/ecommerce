package com.ecommerce.project.payment.internal.presentation.scheduler;

import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import com.ecommerce.project.payment.internal.application.command.FindExpirationCandidatesCommand;
import com.ecommerce.project.payment.internal.application.usecase.ExpirePaymentUseCase;
import com.ecommerce.project.payment.internal.application.usecase.FindExpirationCandidatesUseCase;
import com.ecommerce.project.payment.internal.config.PaymentExpirationProperties;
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
public class ExpirePaymentScheduler {

    private final ExpirePaymentUseCase expirePaymentUseCase;
    private final FindExpirationCandidatesUseCase findExpirationCandidatesUseCase;
    private final PaymentExpirationProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "#{@paymentExpirationInterval.toMillis()}")
    public void expire() {
        if (!properties.enabled()) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock);
        long cursor = 0L;
        while (true) {
            List<Long> paymentIds = findExpirationCandidatesUseCase.execute(
                    new FindExpirationCandidatesCommand(cursor, cutoff, properties.batchSize())
            ).paymentIds();
            if (paymentIds.isEmpty()) {
                return;
            }
            for (Long paymentId : paymentIds) {
                try {
                    expirePaymentUseCase.execute(new ExpirePaymentCommand(paymentId));
                } catch (RuntimeException exception) {
                    log.error("결제 만료 실패 paymentId={}", paymentId, exception);
                }
            }
            cursor = paymentIds.getLast();
        }
    }
}
