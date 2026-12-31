package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.domain.User;

public record UpdateUserResult(
        Long userId,
        String name
) {

    public static UpdateUserResult from(final User user) {
        return new UpdateUserResult(user.getId(), user.getName());
    }
}
