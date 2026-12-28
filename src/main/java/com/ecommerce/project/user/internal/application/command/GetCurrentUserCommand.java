package com.ecommerce.project.user.internal.application.command;
import jakarta.validation.constraints.NotNull;
public record GetCurrentUserCommand(@NotNull Long userId) {}
