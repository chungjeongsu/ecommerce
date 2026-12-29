package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import com.ecommerce.project.user.internal.application.result.UpdateUserResult;
import com.ecommerce.project.user.internal.application.usecase.UpdateUserUseCase;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class UpdateUserUseCaseImpl implements UpdateUserUseCase {
    private final UserRepository userRepository;

    @Override
    @Transactional
    public UpdateUserResult execute(final UpdateUserCommand command) {
        User user = findActiveUserForUpdate(command.userId()); // 인증된 본인 계정을 잠근 후 상태 확인
        user.changeName(command.name()); // 기존 도메인 이름 규칙 적용
        User savedUser = userRepository.save(user); // 변경 저장
        return toResult(savedUser);
    }

    private User findActiveUserForUpdate(final Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
    }

    private UpdateUserResult toResult(final User user) {
        return new UpdateUserResult(user.getId(), user.getName());
    }
}
