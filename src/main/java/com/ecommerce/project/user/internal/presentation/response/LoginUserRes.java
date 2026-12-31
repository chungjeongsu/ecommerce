package com.ecommerce.project.user.internal.presentation.response;

import com.ecommerce.project.user.internal.application.result.LoginUserResult;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record LoginUserRes(
        long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status
) {

    public static LoginUserRes from(final LoginUserResult result) {
        return new LoginUserRes(result.userId(), result.name(), result.email(), result.role(), result.status());
    }
}
