package com.ecommerce.project.user.internal.persist;
import java.time.Instant;
import com.ecommerce.project.user.internal.domain.UserRole;
public record UserSessionRecord(long userId, UserRole role, Instant issuedAt, Instant lastAccessAt) {}
