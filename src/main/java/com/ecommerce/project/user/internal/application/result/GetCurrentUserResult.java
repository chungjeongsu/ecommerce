package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record GetCurrentUserResult(
        Long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status
) {

    public static GetCurrentUserResult from(final User user) {
        return new GetCurrentUserResult(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus());
    }
}
