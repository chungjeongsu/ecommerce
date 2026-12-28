package com.ecommerce.project.user.internal.application.command;
import jakarta.validation.constraints.*;
import com.ecommerce.project.user.internal.domain.UserRole;
public record LoginUserCommand(@NotNull @Pattern(regexp="^[^\\s@]+@[^\\s@]+$") String email, @NotNull UserRole role, @NotNull @Size(min=7,max=8) String password) {
 @Override public String toString() { return "LoginUserCommand[credentials redacted]"; }
}
