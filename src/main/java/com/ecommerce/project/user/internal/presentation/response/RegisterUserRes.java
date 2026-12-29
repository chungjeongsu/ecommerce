package com.ecommerce.project.user.internal.presentation.response;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;
public record RegisterUserRes(Long userId, String name, String email, UserRole role, UserStatus status) {}
