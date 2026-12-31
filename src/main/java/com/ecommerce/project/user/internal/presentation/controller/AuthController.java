package com.ecommerce.project.user.internal.presentation.controller;

import com.ecommerce.project.user.internal.application.command.LogoutUserCommand;
import com.ecommerce.project.user.internal.application.usecase.LoginUserUseCase;
import com.ecommerce.project.user.internal.application.usecase.LogoutUserUseCase;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie;
import com.ecommerce.project.user.internal.presentation.request.LoginUserReq;
import com.ecommerce.project.user.internal.presentation.response.LoginUserRes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final LogoutUserUseCase logoutUserUseCase;
    private final LoginUserUseCase loginUserUseCase;
    private final UserSessionCookie userSessionCookie;

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(final HttpServletRequest request) {
        var result = logoutUserUseCase.execute(new LogoutUserCommand(userSessionCookie.extract(request)));
        var response = ResponseEntity.noContent().header("Cache-Control", "no-store");
        if (result.deleteCookie()) {
            response.header("Set-Cookie", userSessionCookie.delete());
        }
        return response.build();
    }

    @PostMapping("/auth/login")
    public ResponseEntity<LoginUserRes> login(@Valid @RequestBody final LoginUserReq request) {
        var result = loginUserUseCase.execute(request.toCommand());
        return ResponseEntity.ok()
                .header("Set-Cookie", userSessionCookie.issue(result.sessionId()))
                .header("Cache-Control", "no-store")
                .body(LoginUserRes.from(result));
    }
}
