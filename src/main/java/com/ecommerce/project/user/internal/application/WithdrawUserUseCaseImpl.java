package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class WithdrawUserUseCaseImpl {
    private final UserRepository userRepository;

    @Transactional
    public void withdraw(@NotNull @Valid final WithdrawUserCommand command) {
        User user = findActiveUserForUpdate(command.userId()); // 가입과 같은 이메일/ID 순서로 잠금
        user.withdraw(); // 기존 도메인 상태 전이 재사용
        userRepository.save(user); // 프록시 정상 반환 시 커밋 완료
    }

    private User findActiveUserForUpdate(final Long userId) {
        String email = userRepository.findEmailById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
        return userRepository.findAllByEmailForUpdate(email).stream()
                .filter(user -> userId.equals(user.getId()))
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .findFirst()
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
    }
}
