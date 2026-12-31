package com.ecommerce.project.user.internal.presentation.response;

import com.ecommerce.project.user.internal.application.result.GetCurrentUserResult;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;

public record GetCurrentUserRes(
        Long userId,
        String name,
        String email,
        UserRole role,
        UserStatus status
) {

    public static GetCurrentUserRes from(final GetCurrentUserResult result) {
        return new GetCurrentUserRes(result.userId(), result.name(), result.email(), result.role(), result.status());
    }
}
