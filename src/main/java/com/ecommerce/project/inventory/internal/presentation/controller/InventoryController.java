package com.ecommerce.project.inventory.internal.presentation.controller;

import com.ecommerce.project.inventory.internal.application.usecase.CloseInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import com.ecommerce.project.inventory.internal.presentation.response.ResumeInventoryRes;
import com.ecommerce.project.inventory.internal.presentation.request.CloseInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.response.CloseInventoryRes;
import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.presentation.request.CreateInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.request.UpdateInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.response.CreateInventoryRes;
import com.ecommerce.project.inventory.internal.presentation.response.UpdateInventoryRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InventoryController {
    private final CloseInventoryUseCase closeInventoryUseCase;
    private final ResumeInventoryUseCase resumeInventoryUseCase;
    private final CreateInventoryUseCase createInventoryUseCase;
    private final UpdateInventoryUseCase updateInventoryUseCase;

    @PatchMapping("/variants/{variantId}/inventory/status")
    public Object close(@PathVariable Long variantId, @Valid @RequestBody CloseInventoryReq request) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        if ("ACTIVE".equals(request.status())) {
            return ResumeInventoryRes.from(resumeInventoryUseCase.execute(new ResumeInventoryCommand(request.sellerId(), variantId)));
        }
        return CloseInventoryRes.from(closeInventoryUseCase.execute(request.toCommand(variantId)));
    }

    @PostMapping("/variants/{variantId}/inventory")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateInventoryRes create(@PathVariable Long variantId, @Valid @RequestBody CreateInventoryReq request) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        return CreateInventoryRes.from(createInventoryUseCase.execute(request.toCommand(variantId)));
    }

    @PatchMapping("/variants/{variantId}/inventory/quantity")
    public UpdateInventoryRes updateQuantity(
            @PathVariable Long variantId,
            @Valid @RequestBody UpdateInventoryReq request
    ) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        return UpdateInventoryRes.from(updateInventoryUseCase.execute(request.toCommand(variantId)));
    }
}
