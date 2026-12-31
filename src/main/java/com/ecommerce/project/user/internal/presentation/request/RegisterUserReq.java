package com.ecommerce.project.user.internal.presentation.request;

import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.domain.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterUserReq(
        @NotBlank String name,
        @NotNull
        @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email,
        @NotNull
        @Size(min = 7, max = 8) String password,
        @NotNull UserRole role
) {

    public RegisterUserCommand toCommand() {
        return new RegisterUserCommand(name, email, password, role);
    }

    @Override
    public String toString() {
        return "RegisterUserReq[credentials redacted]";
    }
}
