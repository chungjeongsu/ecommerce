package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WithdrawUserUseCaseImplTest {
    @Test @DisplayName("같은 이메일 계정을 먼저 잠그고 본인의 상태만 탈퇴로 저장한다")
    void withdraw() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("본인이름", "user@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", 1L);
        when(repository.findEmailById(1L)).thenReturn(Optional.of(user.getEmail()));
        when(repository.findAllByEmailForUpdate(user.getEmail())).thenReturn(List.of(user));
        when(repository.save(user)).thenReturn(user);
        // when
        new WithdrawUserUseCaseImpl(repository).withdraw(new WithdrawUserCommand(1L));
        // then
        assertEquals(UserStatus.WITHDRAWN, user.getStatus());
        var order = inOrder(repository);
        order.verify(repository).findEmailById(1L);
        order.verify(repository).findAllByEmailForUpdate("user@domain");
        order.verify(repository).save(user);
        verify(repository, never()).delete(any());
    }

    @Test @DisplayName("탈퇴 Command는 인증된 본인 ID를 필수로 요구한다")
    void requiredIdentity() {
        // given
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            // when & then
            assertTrue(validator.validate(new WithdrawUserCommand(1L)).isEmpty());
            assertEquals("userId", validator.validate(new WithdrawUserCommand(null))
                    .iterator().next().getPropertyPath().toString());
        }
    }

    @Test @DisplayName("미존재 및 탈퇴 계정은 다시 저장하지 않는다")
    void unavailable() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("본인이름", "user@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", 1L);
        user.withdraw();
        when(repository.findEmailById(1L)).thenReturn(Optional.of(user.getEmail()));
        when(repository.findEmailById(2L)).thenReturn(Optional.empty());
        when(repository.findAllByEmailForUpdate(user.getEmail())).thenReturn(List.of(user));
        var useCase = new WithdrawUserUseCaseImpl(repository);
        // when & then
        assertThrows(BusinessException.class, () -> useCase.withdraw(new WithdrawUserCommand(1L)));
        assertThrows(BusinessException.class, () -> useCase.withdraw(new WithdrawUserCommand(2L)));
        verify(repository, never()).save(any());
    }
}
