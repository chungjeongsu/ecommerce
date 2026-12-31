package com.ecommerce.project.user.internal.presentation.request;

import com.ecommerce.project.user.internal.application.command.LoginUserCommand;
import com.ecommerce.project.user.internal.domain.UserRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginUserReq(
        @NotNull
        @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email,
        @NotNull UserRole role,
        @NotNull
        @Size(min = 7, max = 8) String password
) {

    public LoginUserCommand toCommand() {
        return new LoginUserCommand(email, role, password);
    }

    @Override
    public String toString() {
        return "LoginUserReq[credentials redacted]";
    }
}
