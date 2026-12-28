package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.application.result.LoginUserAuthenticationResult;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import lombok.RequiredArgsConstructor;
@Service @RequiredArgsConstructor
public class LoginUserUseCaseImpl {
 private final UserRepository users;
 private final PasswordEncoder encoder;
 @Transactional(readOnly=true, propagation=Propagation.REQUIRES_NEW)
 public long findCandidate(LoginUserCommand command) {
  return users.findByEmailAndRole(command.email(),command.role()).orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED)).getId();
 }
 @Transactional(readOnly=true, propagation=Propagation.REQUIRES_NEW)
 public LoginUserAuthenticationResult authenticate(long id, LoginUserCommand command) {
  var user=users.findById(id).orElseThrow(() -> new BusinessException(UserErrorCode.UNAUTHENTICATED));
  if(user.getStatus()!=UserStatus.ACTIVE || !encoder.matches(command.password(),user.getPasswordHash())) throw new BusinessException(UserErrorCode.UNAUTHENTICATED);
  return new LoginUserAuthenticationResult(user.getId(),user.getName(),user.getEmail(),user.getRole(),user.getStatus());
 }
}
