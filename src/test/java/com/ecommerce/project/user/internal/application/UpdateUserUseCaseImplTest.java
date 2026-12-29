package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.global.exception.BusinessException;
import java.util.Optional;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UpdateUserUseCaseImplTest {
    @Test @DisplayName("이름 경계와 trim을 적용하고 다른 속성을 보존한다")
    void names() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("원래이름", "name@domain", "$2a$10$" + "a".repeat(53), UserRole.SELLER);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(repository.save(user)).thenReturn(user);
        var useCase = new UpdateUserUseCaseImpl(repository);
        // when & then
        for (String name : new String[]{" 두자 ", "123456"}) {
            assertEquals(name.trim(), useCase.execute(new UpdateUserCommand(1L, name)).name());
        }
        for (String name : new String[]{"1", "1234567", "   ", "", null}) {
            assertThrows(IllegalArgumentException.class, () -> useCase.execute(new UpdateUserCommand(1L, name)));
            assertEquals("123456", user.getName());
        }
        assertEquals("name@domain", user.getEmail());
        assertEquals(UserRole.SELLER, user.getRole());
        assertEquals("$2a$10$" + "a".repeat(53), user.getPasswordHash());
    }

    @Test @DisplayName("변경 Command는 인증 사용자 ID와 이름을 필수로 요구한다")
    void requiredCommandInputs() {
        // given
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            // when & then
            assertTrue(validator.validate(new UpdateUserCommand(1L, "새이름")).isEmpty());
            assertEquals("userId", validator.validate(new UpdateUserCommand(null, "새이름"))
                    .iterator().next().getPropertyPath().toString());
            for (String name : new String[]{null, "", "   "}) {
                assertEquals("name", validator.validate(new UpdateUserCommand(1L, name))
                        .iterator().next().getPropertyPath().toString());
            }
        }
    }

    @Test @DisplayName("탈퇴 및 미존재 계정은 변경하거나 저장하지 않는다")
    void unavailable() {
        // given
        var repository = mock(UserRepository.class);
        var user = User.of("원래이름", "name@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        user.withdraw();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(repository.findByIdForUpdate(2L)).thenReturn(Optional.empty());
        var useCase = new UpdateUserUseCaseImpl(repository);
        // when & then
        for (long id : new long[]{1, 2}) {
            assertThrows(BusinessException.class, () -> useCase.execute(new UpdateUserCommand(id, "새이름")));
        }
        assertEquals("원래이름", user.getName());
        verify(repository, never()).save(any());
    }
}
