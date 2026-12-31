package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.user.internal.application.result.ResolveUserSessionResult;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserSessionRecord;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResolveUserSessionUseCaseImpl implements ResolveUserSessionUseCase {
    private final UserSessionRepository userSessionRepository;

    @Override
    public ResolveUserSessionResult execute(final ResolveUserSessionCommand command) {
        UserSessionRecord session = userSessionRepository.authenticate(command.sessionId())
                .orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
        return ResolveUserSessionResult.from(session);
    }
}
