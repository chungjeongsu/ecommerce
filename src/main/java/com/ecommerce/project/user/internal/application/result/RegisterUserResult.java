package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record RegisterUserResult(
        Long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status
) {

    public static RegisterUserResult from(final User user) {
        return new RegisterUserResult(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus());
    }
}
