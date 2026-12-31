package com.ecommerce.project.user.internal.presentation.response;

import com.ecommerce.project.user.internal.application.result.UpdateUserResult;

public record UpdateUserRes(
        Long userId,
        String name
) {

    public static UpdateUserRes from(final UpdateUserResult result) {
        return new UpdateUserRes(result.userId(), result.name());
    }
}
