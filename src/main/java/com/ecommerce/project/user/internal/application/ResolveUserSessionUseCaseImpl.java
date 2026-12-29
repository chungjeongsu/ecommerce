package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.user.internal.application.result.ResolveUserSessionResult;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
@Service @RequiredArgsConstructor
public class ResolveUserSessionUseCaseImpl implements ResolveUserSessionUseCase {
 private final UserSessionRepository sessions;
 public ResolveUserSessionResult execute(ResolveUserSessionCommand command) {
  var record=sessions.authenticate(command.sessionId()).orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
  return new ResolveUserSessionResult(record.userId(),record.role());
 }
}
