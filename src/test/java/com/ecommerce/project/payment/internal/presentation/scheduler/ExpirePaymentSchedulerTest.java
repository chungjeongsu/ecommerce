package com.ecommerce.project.payment.internal.presentation.scheduler;

import static org.mockito.Mockito.*;
import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.ExpirePaymentUseCase;
import com.ecommerce.project.payment.internal.config.PaymentExpirationProperties;
import com.ecommerce.project.payment.internal.application.usecase.FindExpirationCandidatesUseCase;
import com.ecommerce.project.payment.internal.application.command.FindExpirationCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindExpirationCandidatesResult;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;

class ExpirePaymentSchedulerTest {
    @Test @DisplayName("개별 만료 실패 이후에도 다음 ID와 다음 배치를 처리한다")
    void continuesAfterFailure() {
        // given
        var recovery = mock(ExpirePaymentUseCase.class);
        var repository = mock(FindExpirationCandidatesUseCase.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var cutoff = LocalDateTime.now(clock);
        when(repository.execute(new FindExpirationCandidatesCommand(0L, cutoff, 2))).thenReturn(new FindExpirationCandidatesResult(List.of(1L, 2L)));
        when(repository.execute(new FindExpirationCandidatesCommand(2L, cutoff, 2))).thenReturn(new FindExpirationCandidatesResult(List.of(3L)));
        when(repository.execute(new FindExpirationCandidatesCommand(3L, cutoff, 2))).thenReturn(new FindExpirationCandidatesResult(List.of()));
        when(recovery.execute(new ExpirePaymentCommand(1L))).thenThrow(new IllegalStateException());
        var scheduler = new ExpirePaymentScheduler(recovery, repository,
            new PaymentExpirationProperties(true, 2, Duration.ofMinutes(1)), clock);
        // when
        scheduler.expire();
        // then
        verify(recovery).execute(new ExpirePaymentCommand(2L));
        verify(recovery).execute(new ExpirePaymentCommand(3L));
    }

    @Test @DisplayName("비활성화된 만료 스케줄은 조회와 만료를 실행하지 않는다")
    void disabled() {
        // given
        var recovery = mock(ExpirePaymentUseCase.class);
        var repository = mock(FindExpirationCandidatesUseCase.class);
        var scheduler = new ExpirePaymentScheduler(recovery, repository,
            new PaymentExpirationProperties(false, 2, Duration.ofMinutes(1)), Clock.systemUTC());
        // when
        scheduler.expire();
        // then
        verifyNoInteractions(recovery, repository);
    }
}
