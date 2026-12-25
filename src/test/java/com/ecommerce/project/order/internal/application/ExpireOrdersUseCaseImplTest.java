package com.ecommerce.project.order.internal.application;

import static org.mockito.Mockito.*;
import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.application.result.ExpireOrderResult;
import com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExpireOrdersUseCaseImplTest {
    @Test @DisplayName("성공 건너뜀 예외 이후에도 모든 후보를 처리한다")
    void processesAllCandidates() {
        // given
        var repository = mock(OrderRepository.class);
        var single = mock(ExpireOrderUseCase.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var now = LocalDateTime.now(clock);
        when(repository.findExpiredCandidateIds(now)).thenReturn(List.of(1L, 2L, 3L, 4L));
        when(single.execute(new ExpireOrderCommand(1L, now))).thenReturn(new ExpireOrderResult(false));
        when(single.execute(new ExpireOrderCommand(2L, now))).thenReturn(new ExpireOrderResult(true));
        when(single.execute(new ExpireOrderCommand(3L, now))).thenThrow(new IllegalStateException());
        var useCase = new ExpireOrdersUseCaseImpl(repository, single, clock);
        // when
        useCase.execute();
        // then
        verify(repository, times(1)).findExpiredCandidateIds(now);
        for (long id = 1; id <= 4; id++) verify(single).execute(new ExpireOrderCommand(id, now));
    }
    @Test @DisplayName("후보가 없으면 처리하지 않고 다음 실행에서 다시 조회한다")
    void queriesAgainOnNextExecution() {
        // given
        var repository = mock(OrderRepository.class);
        var single = mock(ExpireOrderUseCase.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var now = LocalDateTime.now(clock);
        when(repository.findExpiredCandidateIds(now)).thenReturn(List.of(), List.of(5L));
        var useCase = new ExpireOrdersUseCaseImpl(repository, single, clock);
        // when
        useCase.execute();
        // then
        verifyNoInteractions(single);
        // when
        useCase.execute();
        // then
        verify(repository, times(2)).findExpiredCandidateIds(now);
        verify(single).execute(new ExpireOrderCommand(5L, now));
    }
}
