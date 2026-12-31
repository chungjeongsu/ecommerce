package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.application.result.LoginUserAuthenticationResult;
import com.ecommerce.project.user.internal.application.result.LoginUserResult;
import com.ecommerce.project.user.internal.application.usecase.LoginUserUseCase;
import com.ecommerce.project.user.internal.persist.UserSessionLock;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class LoginUserUseCaseFacade implements LoginUserUseCase {
    private final LoginUserUseCaseImpl authentication;
    private final UserSessionLock userSessionLock;
    private final UserSessionRepository userSessionRepository;

    @Override
    public LoginUserResult execute(final LoginUserCommand command) {
        long userId = authentication.findCandidate(command);
        return userSessionLock.withLock(userId, () -> {
            LoginUserAuthenticationResult authenticatedUser = authentication.authenticate(userId, command);
            String sessionId = userSessionRepository.issue(authenticatedUser.userId(), authenticatedUser.role());
            return LoginUserResult.from(authenticatedUser, sessionId);
        });
    }
}
