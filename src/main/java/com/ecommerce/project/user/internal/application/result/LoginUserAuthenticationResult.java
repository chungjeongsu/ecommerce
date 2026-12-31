package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record LoginUserAuthenticationResult(
        long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status
) {

    public static LoginUserAuthenticationResult from(final User user) {
        return new LoginUserAuthenticationResult(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus());
    }

    @Override
    public String toString() {
        return "LoginUserAuthenticationResult[redacted]";
    }
}
