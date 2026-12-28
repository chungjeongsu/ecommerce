package com.ecommerce.project.user.internal.presentation.controller;
import com.ecommerce.project.user.internal.application.usecase.LoginUserUseCase;
import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie;
import com.ecommerce.project.user.internal.presentation.request.LoginUserReq;
import com.ecommerce.project.user.internal.presentation.response.LoginUserRes;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import lombok.RequiredArgsConstructor;
@RestController @RequiredArgsConstructor
public class AuthController {
 private final com.ecommerce.project.user.internal.application.usecase.LogoutUserUseCase logout;
 private final LoginUserUseCase login;
 private final UserSessionCookie cookies;
 @PostMapping("/auth/logout") public ResponseEntity<Void> logout(jakarta.servlet.http.HttpServletRequest request) {
  var result=logout.execute(new com.ecommerce.project.user.internal.application.command.LogoutUserCommand(cookies.extract(request)));
  var response=ResponseEntity.noContent().header("Cache-Control","no-store");
  if(result.deleteCookie()) response.header("Set-Cookie",cookies.delete());
  return response.build();
 }
 @PostMapping("/auth/login") public ResponseEntity<LoginUserRes> login(@jakarta.validation.Valid @RequestBody LoginUserReq request) {
  var user=login.execute(new LoginUserCommand(request.email(),request.role(),request.password()));
  return ResponseEntity.ok().header("Set-Cookie",cookies.issue(user.sessionId())).header("Cache-Control","no-store").body(new LoginUserRes(user.userId(),user.name(),user.email(),user.role(),user.status()));
 }
}
