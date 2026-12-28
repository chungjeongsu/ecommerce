package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.internal.application.command.LogoutUserCommand;
import com.ecommerce.project.user.internal.application.result.LogoutUserResult;
import com.ecommerce.project.user.internal.application.usecase.LogoutUserUseCase;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class LogoutUserUseCaseImpl implements LogoutUserUseCase {
 private final UserSessionRepository sessions;

 @Override
 public LogoutUserResult execute(final LogoutUserCommand command) {
  deleteCurrentSession(command.sessionId()); // 현재 장치의 세션 삭제
  return toResult(); // Cookie 삭제 의도 반환
 }

 private void deleteCurrentSession(String sessionId) {
  if(sessionId!=null && !sessionId.isBlank()) sessions.delete(sessionId);
 }

 private LogoutUserResult toResult() {
  return new LogoutUserResult(true);
 }
}
