package com.ecommerce.project.user.internal.application.result;

import com.ecommerce.project.user.internal.persist.UserSessionRecord;
import com.ecommerce.project.user.internal.domain.UserRole;

public record ResolveUserSessionResult(
        long userId,
        UserRole role
) {

    public static ResolveUserSessionResult from(final UserSessionRecord session) {
        return new ResolveUserSessionResult(session.userId(), session.role());
    }
}
