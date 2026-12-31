package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ResumeInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ResumeInventoryUseCaseImpl implements ResumeInventoryUseCase {

    private final InventoryRepository inventoryRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final LockProductVariantsApi lockProductVariantsApi;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResumeInventoryResult execute(final ResumeInventoryCommand command) {
        ensureValidCommand(command);
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        ensureSellerAuthorized(authorization);

        var variant = lockProductVariantsApi.execute(new LockProductVariantsReq(List.of(command.variantId())))
                .variants().getFirst();
        ensureSellerOwnsVariant(command.sellerId(), variant.sellerId());
        ensureVariantNotDeleted(variant);
        Inventory inventory = findInventoryForUpdate(command.variantId());
        ensureInventoryClosed(inventory);

        inventory.resume();
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);
        return ResumeInventoryResult.from(savedInventory);
    }

    private void ensureValidCommand(final ResumeInventoryCommand command) {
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

    private void ensureVariantNotDeleted(final VariantInfo variant) {
        if (variant.productDeleted() || variant.variantDeleted()) {
            throw new BusinessException(InventoryErrorCode.VARIANT_NOT_ACTIVE);
        }
    }

    private Inventory findInventoryForUpdate(final Long variantId) {
        return inventoryRepository.findByVariantIdForUpdate(variantId)
                .orElseThrow(() -> new BusinessException(InventoryErrorCode.INVENTORY_NOT_FOUND));
    }

    private void ensureInventoryClosed(final Inventory inventory) {
        if (inventory.getStatus() != InventoryStatus.CLOSED) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_CLOSED);
        }
    }
}
