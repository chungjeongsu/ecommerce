package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.persist.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawUserUseCaseFacadeTest {
    @Test @DisplayName("트랜잭션 정상 반환 후 전체 세션을 지우고 성공한다")
    void committed() {
        // given
        var database = mock(WithdrawUserUseCaseImpl.class);
        var sessions = mock(UserSessionRepository.class);
        var facade = new WithdrawUserUseCaseFacade(database, new UserSessionLock(), sessions);
        var command = new WithdrawUserCommand(1L);
        // when
        assertNotNull(facade.execute(command));
        // then
        var order = inOrder(sessions, database);
        order.verify(sessions).block(1L);
        order.verify(database).withdraw(command);
        order.verify(sessions).deleteAll(1L);
        verify(sessions, never()).restoreBlock(anyLong(), anyBoolean());
    }

    @Test @DisplayName("DB 롤백과 커밋 오류는 이전 차단 상태로 복구하고 세션을 보존한다")
    void databaseFailure() {
        // given
        for (boolean previous : new boolean[]{false, true}) {
            var database = mock(WithdrawUserUseCaseImpl.class);
            var sessions = mock(UserSessionRepository.class);
            when(sessions.block(1L)).thenReturn(previous);
            doThrow(new IllegalStateException("DB 실패")).when(database).withdraw(any());
            var facade = new WithdrawUserUseCaseFacade(database, new UserSessionLock(), sessions);
            // when & then
            assertThrows(IllegalStateException.class, () -> facade.execute(new WithdrawUserCommand(1L)));
            verify(sessions).restoreBlock(1L, previous);
            verify(sessions, never()).deleteAll(anyLong());
        }
    }

    @Test @DisplayName("커밋 후 세션 정리 오류는 차단을 복원하지 않고 실패한다")
    void cleanupFailure() {
        // given
        var database = mock(WithdrawUserUseCaseImpl.class);
        var sessions = mock(UserSessionRepository.class);
        doThrow(new IllegalStateException("정리 실패")).when(sessions).deleteAll(1L);
        var facade = new WithdrawUserUseCaseFacade(database, new UserSessionLock(), sessions);
        // when & then
        assertThrows(IllegalStateException.class, () -> facade.execute(new WithdrawUserCommand(1L)));
        verify(database).withdraw(new WithdrawUserCommand(1L));
        verify(sessions, never()).restoreBlock(anyLong(), anyBoolean());
    }
}
