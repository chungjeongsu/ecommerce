package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.CloseInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.CloseInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class CloseInventoryUseCaseImpl implements CloseInventoryUseCase {

    private final InventoryRepository inventoryRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final GetInventoryVariantApi getInventoryVariantApi;

    @Override
    @Transactional
    public CloseInventoryResult execute(@NotNull @Valid final CloseInventoryCommand command) {
        ensureValidCommand(command);
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        ensureSellerAuthorized(authorization);

        var variant = getInventoryVariantApi.execute(new GetInventoryVariantReq(command.variantId()));
        ensureSellerOwnsVariant(command.sellerId(), variant.sellerId());

        Inventory inventory = findInventoryForUpdate(command.variantId());
        ensureInventoryActive(inventory);

        inventory.startClosingAndCloseIfFinished();
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);
        return CloseInventoryResult.from(savedInventory);
    }

    private void ensureValidCommand(final CloseInventoryCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.variantId() == null || command.variantId() <= 0) {
            throw new IllegalArgumentException("판매자와 Variant ID는 양수여야 합니다.");
        }
    }

    private void ensureSellerAuthorized(final AuthorizeSellerRes authorization) {
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(InventoryErrorCode.SELLER_NOT_AUTHORIZED);
        }
    }

    private void ensureSellerOwnsVariant(final Long sellerId, final Long variantSellerId) {
        if (!sellerId.equals(variantSellerId)) {
            throw new BusinessException(InventoryErrorCode.VARIANT_OWNER_MISMATCH);
        }
    }

    private Inventory findInventoryForUpdate(final Long variantId) {
        return inventoryRepository.findByVariantIdForUpdate(variantId)
                .orElseThrow(() -> new BusinessException(InventoryErrorCode.INVENTORY_NOT_FOUND));
    }

    private void ensureInventoryActive(final Inventory inventory) {
        if (inventory.getStatus() != InventoryStatus.ACTIVE) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_ACTIVE);
        }
    }
}
