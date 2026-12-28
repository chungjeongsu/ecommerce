package com.ecommerce.project.user.internal.presentation.controller;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.application.usecase.RegisterUserUseCase;
import com.ecommerce.project.user.internal.presentation.request.RegisterUserReq;
import com.ecommerce.project.user.internal.presentation.response.RegisterUserRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController
@RequiredArgsConstructor
public class UserController {
    private final RegisterUserUseCase registerUserUseCase;
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterUserRes register(@Valid @RequestBody RegisterUserReq request) {
        var result = registerUserUseCase.execute(new RegisterUserCommand(request.name(), request.email(), request.password(), request.role()));
        return new RegisterUserRes(result.userId(), result.name(), result.email(), result.role(), result.status());
    }
}
