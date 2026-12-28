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
 private final LoginUserUseCase login;
 private final UserSessionCookie cookies;
 @PostMapping("/auth/login") public ResponseEntity<LoginUserRes> login(@jakarta.validation.Valid @RequestBody LoginUserReq request) {
  var user=login.execute(new LoginUserCommand(request.email(),request.role(),request.password()));
  return ResponseEntity.ok().header("Set-Cookie",cookies.issue(user.sessionId())).header("Cache-Control","no-store").body(new LoginUserRes(user.userId(),user.name(),user.email(),user.role(),user.status()));
 }
}
