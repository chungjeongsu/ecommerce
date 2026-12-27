package com.ecommerce.project.payment.internal.presentation.scheduler;

import static org.mockito.Mockito.*;
import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.config.PaymentProperties;
import com.ecommerce.project.payment.internal.application.usecase.FindRecoveryCandidatesUseCase;
import com.ecommerce.project.payment.internal.application.command.FindRecoveryCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindRecoveryCandidatesResult;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;

class RecoverPaymentSchedulerTest {
    @Test @DisplayName("개별 복구 실패 이후에도 다음 ID와 다음 배치를 처리한다")
    void continuesAfterFailure() {
        // given
        var recovery = mock(RecoverPaymentUseCase.class);
        var repository = mock(FindRecoveryCandidatesUseCase.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var cutoff = LocalDateTime.now(clock).minusMinutes(5);
        when(repository.execute(new FindRecoveryCandidatesCommand(0L, cutoff, 2))).thenReturn(new FindRecoveryCandidatesResult(List.of(1L, 2L)));
        when(repository.execute(new FindRecoveryCandidatesCommand(2L, cutoff, 2))).thenReturn(new FindRecoveryCandidatesResult(List.of(3L)));
        when(repository.execute(new FindRecoveryCandidatesCommand(3L, cutoff, 2))).thenReturn(new FindRecoveryCandidatesResult(List.of()));
        when(recovery.execute(new RecoverPaymentCommand(1L))).thenThrow(new IllegalStateException());
        var scheduler = new RecoverPaymentScheduler(recovery, repository,
            new PaymentProperties(true, 2, Duration.ofMinutes(1), Duration.ofMinutes(5)), clock);
        // when
        scheduler.recover();
        // then
        verify(recovery).execute(new RecoverPaymentCommand(2L));
        verify(recovery).execute(new RecoverPaymentCommand(3L));
    }

    @Test @DisplayName("비활성화된 복구 스케줄은 조회와 복구를 실행하지 않는다")
    void disabled() {
        // given
        var recovery = mock(RecoverPaymentUseCase.class);
        var repository = mock(FindRecoveryCandidatesUseCase.class);
        var scheduler = new RecoverPaymentScheduler(recovery, repository,
            new PaymentProperties(false, 2, Duration.ofMinutes(1), Duration.ofMinutes(5)), Clock.systemUTC());
        // when
        scheduler.recover();
        // then
        verifyNoInteractions(recovery, repository);
    }
}
