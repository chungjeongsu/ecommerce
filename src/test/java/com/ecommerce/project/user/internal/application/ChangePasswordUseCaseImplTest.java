package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChangePasswordUseCaseImplTest {
    @Test @DisplayName("7자와 8자 새 비밀번호는 BCrypt로 변경된다")
    void validBoundaries() {
        // given
        var encoder = new BCryptPasswordEncoder(4);
        var repository = mock(UserRepository.class);
        var user = User.of("사용자", "user@domain", encoder.encode("oldpass"), UserRole.BUYER);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(repository.save(user)).thenReturn(user);
        var useCase = new ChangePasswordUseCaseImpl(repository, encoder);
        // when & then
        for (String password : new String[]{"newpass", "newpass8"}) {
            String current = password.equals("newpass") ? "oldpass" : "newpass";
            assertNotNull(useCase.execute(new ChangePasswordCommand(1L, current, password)));
            assertTrue(encoder.matches(password, user.getPasswordHash()));
            assertFalse(encoder.matches(current, user.getPasswordHash()));
        }
    }

    @Test @DisplayName("비밀번호 불일치 및 길이 오류는 기존 해시를 보존한다")
    void failuresPreserveHash() {
        // given
        var encoder = new BCryptPasswordEncoder(4);
        var repository = mock(UserRepository.class);
        String hash = encoder.encode("oldpass");
        var user = User.of("사용자", "user@domain", hash, UserRole.BUYER);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        var useCase = new ChangePasswordUseCaseImpl(repository, encoder);
        // when & then
        var mismatch = assertThrows(BusinessException.class,
                () -> useCase.execute(new ChangePasswordCommand(1L, "invalid", "newpass")));
        assertEquals(UserErrorCode.UNAUTHENTICATED, mismatch.getErrorCode());
        for (String password : new String[]{"123456", "123456789", "", null}) {
            assertThrows(BusinessException.class,
                    () -> useCase.execute(new ChangePasswordCommand(1L, "oldpass", password)));
            assertEquals(hash, user.getPasswordHash());
        }
        verify(repository, never()).save(any());
    }

    @Test @DisplayName("탈퇴 및 미존재 계정은 비밀번호를 대조하거나 변경하지 않는다")
    void inactiveUsers() {
        // given
        var repository = mock(UserRepository.class);
        var encoder = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        var user = User.of("사용자", "user@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        user.withdraw();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(repository.findByIdForUpdate(2L)).thenReturn(Optional.empty());
        var useCase = new ChangePasswordUseCaseImpl(repository, encoder);
        // when & then
        for (long id : new long[]{1L, 2L}) {
            assertEquals(UserErrorCode.UNAUTHENTICATED, assertThrows(BusinessException.class,
                    () -> useCase.execute(new ChangePasswordCommand(id, "oldpass", "newpass"))).getErrorCode());
        }
        verifyNoInteractions(encoder);
        verify(repository, never()).save(any());
    }

    @Test @DisplayName("Command 입력을 검증하고 문자열 표현에 비밀번호를 포함하지 않는다")
    void commandValidationAndRedaction() {
        // given
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            // when & then
            assertTrue(validator.validate(new ChangePasswordCommand(1L, "oldpass", "newpass")).isEmpty());
            assertFalse(validator.validate(new ChangePasswordCommand(null, "oldpass", "newpass")).isEmpty());
            assertFalse(validator.validate(new ChangePasswordCommand(1L, null, "newpass")).isEmpty());
            for (String password : new String[]{null, "", "123456", "123456789"}) {
                assertFalse(validator.validate(new ChangePasswordCommand(1L, "oldpass", password)).isEmpty());
            }
            String text = new ChangePasswordCommand(1L, "oldpass", "newpass").toString();
            assertFalse(text.contains("oldpass"));
            assertFalse(text.contains("newpass"));
        }
    }
}
