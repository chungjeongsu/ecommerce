package com.ecommerce.project.order.api.request;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
public record GetPayableOrderReq(@NotNull @Positive Long buyerId, @NotNull UUID orderCode) {}
