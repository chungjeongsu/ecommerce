package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.user.internal.domain.UserRole;
import java.util.Optional;

public interface UserSessionRepository {

    void delete(final String sessionId);

    void deleteAll(final long userId);

    boolean block(final long userId);

    void restoreBlock(final long userId, final boolean previouslyBlocked);

    String issue(final long userId, final UserRole role);

    Optional<UserSessionRecord> authenticate(final String sessionId);
}
