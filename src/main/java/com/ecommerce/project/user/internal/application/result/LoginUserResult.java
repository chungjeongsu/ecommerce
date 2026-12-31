package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record LoginUserResult(
        long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status,
        String sessionId
) {

    public static LoginUserResult from(final LoginUserAuthenticationResult user, final String sessionId) {
        return new LoginUserResult(user.userId(), user.name(), user.email(), user.role(), user.status(), sessionId);
    }

    @Override
    public String toString() {
        return "LoginUserResult[redacted]";
    }
}
