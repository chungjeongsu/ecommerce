package com.ecommerce.project.user.internal.presentation.response;
public record LoginUserRes(long userId, String name, String email, com.ecommerce.project.user.internal.domain.UserRole role, com.ecommerce.project.user.internal.domain.UserStatus status) {}
