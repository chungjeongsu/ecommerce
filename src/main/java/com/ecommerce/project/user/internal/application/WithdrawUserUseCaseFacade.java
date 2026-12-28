package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.application.result.WithdrawUserResult;
import com.ecommerce.project.user.internal.application.usecase.WithdrawUserUseCase;
import com.ecommerce.project.user.internal.persist.UserSessionLock;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class WithdrawUserUseCaseFacade implements WithdrawUserUseCase {
    private final WithdrawUserUseCaseImpl withdrawal;
    private final UserSessionLock locks;
    private final UserSessionRepository sessions;

    @Override
    public WithdrawUserResult execute(final WithdrawUserCommand command) {
        return locks.withLock(command.userId(), () -> withdrawAndRevoke(command));
    }

    private WithdrawUserResult withdrawAndRevoke(final WithdrawUserCommand command) {
        boolean previousBlocked = sessions.block(command.userId());
        try {
            withdrawal.withdraw(command); // 별도 프록시의 정상 반환까지 DB 커밋을 기다린다
        } catch (RuntimeException | Error failure) {
            sessions.restoreBlock(command.userId(), previousBlocked);
            throw failure;
        }
        sessions.deleteAll(command.userId()); // 커밋 후 오류는 그룹 차단을 유지한 채 전파
        return toResult();
    }

    private WithdrawUserResult toResult() {
        return new WithdrawUserResult();
    }
}
