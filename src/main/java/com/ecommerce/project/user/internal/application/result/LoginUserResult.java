package com.ecommerce.project.user.internal.application.result;
public record LoginUserResult(long userId, String name, String email, com.ecommerce.project.user.internal.domain.UserRole role, com.ecommerce.project.user.internal.domain.UserStatus status, String sessionId) { @Override public String toString() { return "LoginUserResult[redacted]"; } }
