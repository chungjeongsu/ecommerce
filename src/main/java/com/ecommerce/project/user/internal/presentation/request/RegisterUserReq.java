package com.ecommerce.project.user.internal.presentation.request;
import com.ecommerce.project.user.internal.domain.UserRole;
import jakarta.validation.constraints.*;
public record RegisterUserReq(@NotBlank String name,
        @NotNull @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email,
        @NotNull @Size(min = 7, max = 8) String password, @NotNull UserRole role) {
    @Override public String toString() { return "RegisterUserReq[credentials redacted]"; }
}
