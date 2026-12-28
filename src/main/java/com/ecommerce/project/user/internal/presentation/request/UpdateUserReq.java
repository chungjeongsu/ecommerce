package com.ecommerce.project.user.internal.presentation.request;
import jakarta.validation.constraints.NotBlank;
public record UpdateUserReq(@NotBlank String name) {}
