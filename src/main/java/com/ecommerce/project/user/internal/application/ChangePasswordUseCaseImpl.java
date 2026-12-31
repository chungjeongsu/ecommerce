package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import com.ecommerce.project.user.internal.application.result.ChangePasswordResult;
import com.ecommerce.project.user.internal.application.usecase.ChangePasswordUseCase;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ChangePasswordUseCaseImpl implements ChangePasswordUseCase {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public ChangePasswordResult execute(final ChangePasswordCommand command) {
        User user = findActiveUserForUpdate(command.userId()); // 본인 계정을 잠근 뒤 최신 상태 조회
        ensureCurrentPasswordMatches(user, command.currentPassword()); // 잠금 보유 중 현재 해시 대조
        ensureNewPasswordValid(command.newPassword()); // 원문 비밀번호 규칙은 Application에서 검증
        String passwordHash = passwordEncoder.encode(command.newPassword());
        user.changePasswordHash(passwordHash); // 기존 Domain 해시 규칙 적용
        userRepository.save(user);
        return toResult();
    }

    private User findActiveUserForUpdate(final Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
    }

    private void ensureCurrentPasswordMatches(final User user, final String currentPassword) {
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessException(UserErrorCode.UNAUTHENTICATED);
        }
    }

    private void ensureNewPasswordValid(final String newPassword) {
        if (newPassword == null || newPassword.length() < 7 || newPassword.length() > 8) {
            throw new BusinessException(UserErrorCode.INVALID_NEW_PASSWORD);
        }
    }

    private ChangePasswordResult toResult() {
        return new ChangePasswordResult();
    }
}
