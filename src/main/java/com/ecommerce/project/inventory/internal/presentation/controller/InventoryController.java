package com.ecommerce.project.inventory.internal.presentation.controller;

import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
import com.ecommerce.project.inventory.internal.presentation.request.CreateInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.response.CreateInventoryRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InventoryController {
    private final CreateInventoryUseCase createInventoryUseCase;

    @PostMapping("/variants/{variantId}/inventory")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateInventoryRes create(@PathVariable Long variantId, @Valid @RequestBody CreateInventoryReq request) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        return CreateInventoryRes.from(createInventoryUseCase.execute(request.toCommand(variantId)));
    }
}
