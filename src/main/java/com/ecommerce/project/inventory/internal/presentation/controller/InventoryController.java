package com.ecommerce.project.inventory.internal.presentation.controller;

import com.ecommerce.project.inventory.internal.application.usecase.CloseInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.presentation.request.CloseInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.request.CreateInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.request.ResumeInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.request.UpdateInventoryReq;
import com.ecommerce.project.inventory.internal.presentation.response.CloseInventoryRes;
import com.ecommerce.project.inventory.internal.presentation.response.CreateInventoryRes;
import com.ecommerce.project.inventory.internal.presentation.response.ResumeInventoryRes;
import com.ecommerce.project.inventory.internal.presentation.response.UpdateInventoryRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
public class InventoryController {
    private final CloseInventoryUseCase closeInventoryUseCase;
    private final ResumeInventoryUseCase resumeInventoryUseCase;
    private final CreateInventoryUseCase createInventoryUseCase;
    private final UpdateInventoryUseCase updateInventoryUseCase;

    @PatchMapping("/variants/{variantId}/inventory/close")
    public CloseInventoryRes close(
            @PathVariable
            @Positive
            final Long variantId,
            @Valid
            @RequestBody
            final CloseInventoryReq request
    ) {
        return CloseInventoryRes.from(closeInventoryUseCase.execute(request.toCommand(variantId)));
    }

    @PatchMapping("/variants/{variantId}/inventory/resume")
    public ResumeInventoryRes resume(
            @PathVariable
            @Positive
            final Long variantId,
            @Valid
            @RequestBody
            final ResumeInventoryReq request
    ) {
        return ResumeInventoryRes.from(resumeInventoryUseCase.execute(request.toCommand(variantId)));
    }

    @PostMapping("/variants/{variantId}/inventory")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateInventoryRes create(
            @PathVariable
            final Long variantId,
            @Valid
            @RequestBody
            final CreateInventoryReq request
    ) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        return CreateInventoryRes.from(createInventoryUseCase.execute(request.toCommand(variantId)));
    }

    @PatchMapping("/variants/{variantId}/inventory/quantity")
    public UpdateInventoryRes updateQuantity(
            @PathVariable
            final Long variantId,
            @Valid
            @RequestBody
            final UpdateInventoryReq request
    ) {
        if (variantId == null || variantId <= 0) {
            throw new IllegalArgumentException("variantId는 양수여야 합니다.");
        }
        return UpdateInventoryRes.from(updateInventoryUseCase.execute(request.toCommand(variantId)));
    }
}
