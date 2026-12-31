package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.application.result.LoginUserAuthenticationResult;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginUserUseCaseImpl {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public long findCandidate(final LoginUserCommand command) {
        return userRepository.findByEmailAndRole(command.email(), command.role())
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED))
                .getId();
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public LoginUserAuthenticationResult authenticate(final long userId, final LoginUserCommand command) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
        ensureActiveUserAndPasswordMatches(user, command.password());
        return LoginUserAuthenticationResult.from(user);
    }

    private void ensureActiveUserAndPasswordMatches(final User user, final String password) {
        if (user.getStatus() != UserStatus.ACTIVE
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(UserErrorCode.UNAUTHENTICATED);
        }
    }
}
