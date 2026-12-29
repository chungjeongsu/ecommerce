package com.ecommerce.project.user.internal.application.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateUserCommand(@NotNull Long userId, @NotBlank String name) {}
