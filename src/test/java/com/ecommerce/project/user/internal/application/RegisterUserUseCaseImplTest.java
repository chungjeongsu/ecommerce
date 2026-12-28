package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.config.PasswordConfig;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class RegisterUserUseCaseImplTest {
    @ParameterizedTest
    @EnumSource(UserRole.class)
    @DisplayName("역할별 가입은 활성 계정과 BCrypt 해시를 저장한다")
    void registration_saves_hash(UserRole role) {
        // given
        var repository = mock(UserRepository.class);
        var encoder = new PasswordConfig().passwordEncoder();
        var useCase = new RegisterUserUseCaseImpl(repository, encoder);
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        // when
        var result = useCase.execute(new RegisterUserCommand(" 사용자 ", "User@domain", "1234567", role));
        // then
        assertEquals("사용자", result.name());
        assertEquals("User@domain", result.email());
        assertEquals(role, result.role());
        assertEquals(UserStatus.ACTIVE, result.status());
        verify(repository).saveAndFlush(argThat(user -> encoder.matches("1234567", user.getPasswordHash())));
    }
    @ParameterizedTest
    @EnumSource(UserRole.class)
    @DisplayName("탈퇴 이력이 있으면 역할과 무관하게 가입을 거절한다")
    void withdrawn_email_is_rejected(UserRole role) {
        // given
        var repository = mock(UserRepository.class);
        var encoder = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        User withdrawn = User.of("사용자", "user@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER);
        withdrawn.withdraw();
        when(repository.findAllByEmailForUpdate("user@domain")).thenReturn(List.of(withdrawn));
        // when & then
        var exception = assertThrows(BusinessException.class, () -> new RegisterUserUseCaseImpl(repository, encoder)
                .execute(new RegisterUserCommand("사용자", "user@domain", "1234567", role)));
        assertEquals(UserErrorCode.WITHDRAWN_EMAIL, exception.getErrorCode());
        verifyNoInteractions(encoder);
        verify(repository, never()).saveAndFlush(any());
    }
    @Test
    @DisplayName("동일 역할 가입은 거절하고 다른 역할 가입은 허용한다")
    void active_role_policy() {
        // given
        var repository = mock(UserRepository.class);
        var encoder = new PasswordConfig().passwordEncoder();
        User buyer = User.of("구매자", "user@domain", encoder.encode("1234567"), UserRole.BUYER);
        when(repository.findAllByEmailForUpdate("user@domain")).thenReturn(List.of(buyer));
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var useCase = new RegisterUserUseCaseImpl(repository, encoder);
        // when & then
        assertEquals(UserErrorCode.DUPLICATE_USER, assertThrows(BusinessException.class,
                () -> useCase.execute(new RegisterUserCommand("사용자", "user@domain", "1234567", UserRole.BUYER))).getErrorCode());
        assertEquals(UserRole.SELLER, useCase.execute(new RegisterUserCommand("판매자", "user@domain", "1234567", UserRole.SELLER)).role());
    }
    @Test
    @DisplayName("이메일 역할 고유 제약만 중복 오류로 변환한다")
    void specific_constraint_only() {
        // given
        var repository = mock(UserRepository.class);
        var useCase = new RegisterUserUseCaseImpl(repository, new PasswordConfig().passwordEncoder());
        var command = new RegisterUserCommand("사용자", "user@domain", "1234567", UserRole.BUYER);
        var unrelated = new DataIntegrityViolationException("unrelated");
        when(repository.saveAndFlush(any())).thenThrow(unrelated);
        // when & then
        assertSame(unrelated, assertThrows(DataIntegrityViolationException.class, () -> useCase.execute(command)));
        doThrow(new DataIntegrityViolationException("duplicate",
                new org.hibernate.exception.ConstraintViolationException("duplicate", new java.sql.SQLException(), "users.uk_users_email_role"))).when(repository).saveAndFlush(any());
        assertEquals(UserErrorCode.DUPLICATE_USER, assertThrows(BusinessException.class, () -> useCase.execute(command)).getErrorCode());
    }
}
