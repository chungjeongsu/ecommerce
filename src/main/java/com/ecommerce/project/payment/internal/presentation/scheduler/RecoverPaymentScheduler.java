package com.ecommerce.project.payment.internal.presentation.scheduler;

import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.config.PaymentProperties;
import com.ecommerce.project.payment.internal.application.usecase.FindRecoveryCandidatesUseCase;
import com.ecommerce.project.payment.internal.application.command.FindRecoveryCandidatesCommand;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RecoverPaymentScheduler {
    private final RecoverPaymentUseCase recovery;
    private final FindRecoveryCandidatesUseCase candidates;
    private final PaymentProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "#{@paymentRecoveryInterval.toMillis()}")
    public void recover() {
        if (!properties.enabled()) return;
        long cursor = 0L;
        var cutoff = LocalDateTime.now(clock).minus(properties.stalledAfter());
        while (true) {
            var ids = candidates.execute(new FindRecoveryCandidatesCommand(cursor, cutoff, properties.batchSize())).paymentIds();
            if (ids.isEmpty()) return;
            for (Long id : ids) {
                try { recovery.execute(new RecoverPaymentCommand(id)); }
                catch (RuntimeException ex) { log.error("결제 복구 실패 paymentId={}", id, ex); }
            }
            cursor = ids.getLast();
        }
    }
}
