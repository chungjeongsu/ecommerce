package com.ecommerce.project.user.internal.presentation.auth;

import com.ecommerce.project.user.internal.domain.UserRole;

public record AuthenticatedUser(
        long userId,
        UserRole role
) {
    public static final String ATTRIBUTE = AuthenticatedUser.class.getName();
}
