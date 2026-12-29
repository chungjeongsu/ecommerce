package com.ecommerce.project.user.internal.presentation.auth;
public record AuthenticatedUser(long userId, com.ecommerce.project.user.internal.domain.UserRole role) {
 public static final String ATTRIBUTE=AuthenticatedUser.class.getName();
}
