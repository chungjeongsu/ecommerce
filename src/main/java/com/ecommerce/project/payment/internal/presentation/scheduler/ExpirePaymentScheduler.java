package com.ecommerce.project.payment.internal.presentation.scheduler;

import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.ExpirePaymentUseCase;
import com.ecommerce.project.payment.internal.config.PaymentExpirationProperties;
import com.ecommerce.project.payment.internal.application.usecase.FindExpirationCandidatesUseCase;
import com.ecommerce.project.payment.internal.application.command.FindExpirationCandidatesCommand;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExpirePaymentScheduler {
    private final ExpirePaymentUseCase expiration;
    private final FindExpirationCandidatesUseCase candidates;
    private final PaymentExpirationProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "#{@paymentExpirationInterval.toMillis()}")
    public void expire() {
        if (!properties.enabled()) return;
        long cursor = 0L;
        var cutoff = LocalDateTime.now(clock);
        while (true) {
            var ids = candidates.execute(new FindExpirationCandidatesCommand(cursor, cutoff, properties.batchSize())).paymentIds();
            if (ids.isEmpty()) return;
            for (Long id : ids) {
                try { expiration.execute(new ExpirePaymentCommand(id)); }
                catch (RuntimeException ex) { log.error("결제 만료 실패 paymentId={}", id, ex); }
            }
            cursor = ids.getLast();
        }
    }
}
