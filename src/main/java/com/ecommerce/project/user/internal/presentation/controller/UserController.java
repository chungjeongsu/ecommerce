package com.ecommerce.project.user.internal.presentation.controller;
import com.ecommerce.project.user.internal.application.usecase.ChangePasswordUseCase;
import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import com.ecommerce.project.user.internal.presentation.request.ChangePasswordReq;
import com.ecommerce.project.user.internal.application.usecase.UpdateUserUseCase;
import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import com.ecommerce.project.user.internal.presentation.request.UpdateUserReq;
import com.ecommerce.project.user.internal.presentation.response.UpdateUserRes;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.application.usecase.RegisterUserUseCase;
import com.ecommerce.project.user.internal.presentation.request.RegisterUserReq;
import com.ecommerce.project.user.internal.presentation.response.RegisterUserRes;
import com.ecommerce.project.user.internal.application.command.GetCurrentUserCommand;
import com.ecommerce.project.user.internal.application.usecase.GetCurrentUserUseCase;
import com.ecommerce.project.user.internal.presentation.auth.AuthenticatedUser;
import com.ecommerce.project.user.internal.presentation.auth.CurrentUser;
import com.ecommerce.project.user.internal.presentation.response.GetCurrentUserRes;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController
@RequiredArgsConstructor
public class UserController {
    private final RegisterUserUseCase registerUserUseCase;
    private final GetCurrentUserUseCase getCurrentUserUseCase;

    private final UpdateUserUseCase updateUserUseCase;
    private final ChangePasswordUseCase changePasswordUseCase;
    private final com.ecommerce.project.user.internal.application.usecase.WithdrawUserUseCase withdrawUserUseCase;
    private final com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie cookies;

    @DeleteMapping("/users/me")
    public ResponseEntity<Void> withdraw(@CurrentUser final AuthenticatedUser user) {
        withdrawUserUseCase.execute(new com.ecommerce.project.user.internal.application.command.WithdrawUserCommand(user.userId()));
        return ResponseEntity.noContent().header("Set-Cookie", cookies.delete())
                .header("Cache-Control", "no-store").build();
    }


    @PatchMapping("/users/me/password")
    public ResponseEntity<Void> changePassword(
            @CurrentUser AuthenticatedUser user,
            @Valid @RequestBody ChangePasswordReq request) {
        changePasswordUseCase.execute(new ChangePasswordCommand(
                user.userId(), request.currentPassword(), request.newPassword()));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/users/me")
    public UpdateUserRes update(
            @CurrentUser AuthenticatedUser user,
            @Valid @RequestBody UpdateUserReq request) {
        var result = updateUserUseCase.execute(new UpdateUserCommand(user.userId(), request.name()));
        return UpdateUserRes.from(result);
    }

    @GetMapping("/users/me")
    public ResponseEntity<GetCurrentUserRes> me(@CurrentUser AuthenticatedUser user) {
        var result = getCurrentUserUseCase.execute(new GetCurrentUserCommand(user.userId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(GetCurrentUserRes.from(result));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterUserRes register(@Valid @RequestBody RegisterUserReq request) {
        var result = registerUserUseCase.execute(new RegisterUserCommand(request.name(), request.email(), request.password(), request.role()));
        return new RegisterUserRes(result.userId(), result.name(), result.email(), result.role(), result.status());
    }
}
