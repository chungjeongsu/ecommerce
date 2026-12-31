package com.ecommerce.project.user.internal.presentation.controller;

import com.ecommerce.project.user.internal.application.command.GetCurrentUserCommand;
import com.ecommerce.project.user.internal.application.command.WithdrawUserCommand;
import com.ecommerce.project.user.internal.application.usecase.ChangePasswordUseCase;
import com.ecommerce.project.user.internal.application.usecase.GetCurrentUserUseCase;
import com.ecommerce.project.user.internal.application.usecase.RegisterUserUseCase;
import com.ecommerce.project.user.internal.application.usecase.UpdateUserUseCase;
import com.ecommerce.project.user.internal.application.usecase.WithdrawUserUseCase;
import com.ecommerce.project.user.internal.presentation.auth.AuthenticatedUser;
import com.ecommerce.project.user.internal.presentation.auth.CurrentUser;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie;
import com.ecommerce.project.user.internal.presentation.request.ChangePasswordReq;
import com.ecommerce.project.user.internal.presentation.request.RegisterUserReq;
import com.ecommerce.project.user.internal.presentation.request.UpdateUserReq;
import com.ecommerce.project.user.internal.presentation.response.GetCurrentUserRes;
import com.ecommerce.project.user.internal.presentation.response.RegisterUserRes;
import com.ecommerce.project.user.internal.presentation.response.UpdateUserRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {

    private final RegisterUserUseCase registerUserUseCase;
    private final GetCurrentUserUseCase getCurrentUserUseCase;
    private final UpdateUserUseCase updateUserUseCase;
    private final ChangePasswordUseCase changePasswordUseCase;
    private final WithdrawUserUseCase withdrawUserUseCase;
    private final UserSessionCookie userSessionCookie;

    @DeleteMapping("/users/me")
    public ResponseEntity<Void> withdraw(@CurrentUser final AuthenticatedUser user) {
        withdrawUserUseCase.execute(new WithdrawUserCommand(user.userId()));
        return ResponseEntity.noContent().header("Set-Cookie", userSessionCookie.delete())
                .header("Cache-Control", "no-store").build();
    }

    @PatchMapping("/users/me/password")
    public ResponseEntity<Void> changePassword(
            @CurrentUser final AuthenticatedUser user,
            @Valid @RequestBody final ChangePasswordReq request) {
        changePasswordUseCase.execute(request.toCommand(user.userId()));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/users/me")
    public UpdateUserRes update(
            @CurrentUser final AuthenticatedUser user,
            @Valid @RequestBody final UpdateUserReq request) {
        var result = updateUserUseCase.execute(request.toCommand(user.userId()));
        return UpdateUserRes.from(result);
    }

    @GetMapping("/users/me")
    public ResponseEntity<GetCurrentUserRes> me(@CurrentUser final AuthenticatedUser user) {
        var result = getCurrentUserUseCase.execute(new GetCurrentUserCommand(user.userId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(GetCurrentUserRes.from(result));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterUserRes register(@Valid @RequestBody final RegisterUserReq request) {
        var result = registerUserUseCase.execute(request.toCommand());
        return RegisterUserRes.from(result);
    }
}
