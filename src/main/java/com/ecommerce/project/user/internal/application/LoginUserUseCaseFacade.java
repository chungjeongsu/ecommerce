package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.application.result.LoginUserResult;
import com.ecommerce.project.user.internal.application.usecase.LoginUserUseCase;
import com.ecommerce.project.user.internal.persist.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
@Service @Validated @RequiredArgsConstructor
public class LoginUserUseCaseFacade implements LoginUserUseCase {
 private final LoginUserUseCaseImpl authentication;
 private final UserSessionLock locks;
 private final UserSessionRepository sessions;
 public LoginUserResult execute(LoginUserCommand command) {
  long id=authentication.findCandidate(command);
  return locks.withLock(id, () -> {
   var user=authentication.authenticate(id,command);
   String sessionId=sessions.issue(user.userId(),user.role());
   return new LoginUserResult(user.userId(),user.name(),user.email(),user.role(),user.status(),sessionId);
  });
 }
}
