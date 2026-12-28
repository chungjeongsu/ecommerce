package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.GetCurrentUserCommand;
import com.ecommerce.project.user.internal.application.result.GetCurrentUserResult;
import com.ecommerce.project.user.internal.application.usecase.GetCurrentUserUseCase;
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
public class GetCurrentUserUseCaseImpl implements GetCurrentUserUseCase {
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public GetCurrentUserResult execute(final GetCurrentUserCommand command) {
        User user = findActiveUser(command.userId()); // 인증된 본인 계정의 현재 상태 조회
        return toResult(user); // 공개 계정 정보 반환
    }

    private User findActiveUser(final Long userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
    }

    private GetCurrentUserResult toResult(final User user) {
        return new GetCurrentUserResult(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus());
    }
}
