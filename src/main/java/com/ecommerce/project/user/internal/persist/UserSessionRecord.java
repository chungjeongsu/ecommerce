package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.user.internal.domain.UserRole;
import java.time.Instant;

public record UserSessionRecord(
        long userId,
        UserRole role,
        Instant issuedAt,
        Instant lastAccessAt
) {}
