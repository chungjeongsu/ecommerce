package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.GetCurrentUserCommand;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GetCurrentUserUseCaseImplTest {
    @Test @DisplayName("인증된 사용자 식별자로 본인의 공개 계정 정보만 조회한다")
    void currentUser() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("사용자", "me@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        ReflectionTestUtils.setField(user, "id", 12L);
        when(repository.findById(12L)).thenReturn(Optional.of(user));
        // when
        var result = new GetCurrentUserUseCaseImpl(repository).execute(new GetCurrentUserCommand(12L));
        // then
        assertEquals(12L, result.userId());
        assertEquals("사용자", result.name());
        assertEquals("me@domain", result.email());
        assertEquals(UserRole.BUYER, result.role());
        assertEquals(UserStatus.ACTIVE, result.status());
        verify(repository).findById(12L);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("인증 직후 삭제된 계정은 인증 실패로 처리한다")
    void deletedUser() {
        // given
        var repository = mock(UserRepository.class);
        when(repository.findById(12L)).thenReturn(Optional.empty());
        // when & then
        assertEquals(UserErrorCode.UNAUTHENTICATED, assertThrows(BusinessException.class,
                () -> new GetCurrentUserUseCaseImpl(repository).execute(new GetCurrentUserCommand(12L))).getErrorCode());
    }

    @Test @DisplayName("세션 인증을 통과해도 탈퇴한 계정의 업무 조회는 거절한다")
    void withdrawnUser() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("사용자", "me@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        user.withdraw();
        when(repository.findById(12L)).thenReturn(Optional.of(user));
        // when & then
        assertEquals(UserErrorCode.UNAUTHENTICATED, assertThrows(BusinessException.class,
                () -> new GetCurrentUserUseCaseImpl(repository).execute(new GetCurrentUserCommand(12L))).getErrorCode());
    }
}
