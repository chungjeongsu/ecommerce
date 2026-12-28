package com.ecommerce.project.user.internal.application.result;
public record LoginUserAuthenticationResult(long userId, String name, String email, com.ecommerce.project.user.internal.domain.UserRole role, com.ecommerce.project.user.internal.domain.UserStatus status) { @Override public String toString() { return "LoginUserAuthenticationResult[redacted]"; } }
