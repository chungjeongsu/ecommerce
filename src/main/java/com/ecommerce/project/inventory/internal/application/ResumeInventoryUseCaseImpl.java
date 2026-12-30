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
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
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
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.variantId() == null || command.variantId() <= 0) {
            throw new IllegalArgumentException("판매자와 Variant ID는 양수여야 합니다.");
        }
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(InventoryErrorCode.SELLER_NOT_AUTHORIZED);
        }
        var variant = lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(command.variantId()))).variants().getFirst();
        if (!command.sellerId().equals(variant.sellerId())) {
            throw new BusinessException(InventoryErrorCode.VARIANT_OWNER_MISMATCH);
        }
        if (variant.productDeleted() || variant.variantDeleted()) {
            throw new BusinessException(InventoryErrorCode.VARIANT_NOT_ACTIVE);
        }
        Inventory inventory = inventoryRepository.findByVariantIdForUpdate(command.variantId())
                .orElseThrow(() -> new BusinessException(InventoryErrorCode.INVENTORY_NOT_FOUND));
        if (inventory.getStatus() != InventoryStatus.CLOSED) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_CLOSED);
        }
        inventory.resume();
        Inventory saved = inventoryRepository.saveAndFlush(inventory);
        return new ResumeInventoryResult(saved.getId(), saved.getTotalQuantity(), saved.getStatus());
    }
}
