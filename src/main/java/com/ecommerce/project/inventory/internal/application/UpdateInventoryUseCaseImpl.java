package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.UpdateInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;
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
public class UpdateInventoryUseCaseImpl implements UpdateInventoryUseCase {
    private final InventoryRepository inventoryRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final GetInventoryVariantApi getInventoryVariantApi;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UpdateInventoryResult execute(final UpdateInventoryCommand command) {
        ensureValidCommand(command);

        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(InventoryErrorCode.SELLER_NOT_AUTHORIZED);
        }

        GetInventoryVariantRes variant = getInventoryVariantApi.execute(
                new GetInventoryVariantReq(command.variantId()));
        if (!command.sellerId().equals(variant.sellerId())) {
            throw new BusinessException(InventoryErrorCode.VARIANT_OWNER_MISMATCH);
        }

        Inventory inventory = inventoryRepository.findByVariantIdForUpdate(command.variantId())
                .orElseThrow(() -> new BusinessException(InventoryErrorCode.INVENTORY_NOT_FOUND));
        ensureActive(inventory);
        ensureQuantityCoversReservations(inventory, command.totalQuantity());

        inventory.changeTotalQuantity(command.totalQuantity());
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);

        return new UpdateInventoryResult(
                savedInventory.getId(), savedInventory.getTotalQuantity(), savedInventory.getStatus());
    }

    private void ensureValidCommand(final UpdateInventoryCommand command) {
        if (command.sellerId() == null || command.sellerId() <= 0
                || command.variantId() == null || command.variantId() <= 0) {
            throw new IllegalArgumentException("재고 변경 요청의 판매자와 Variant ID는 양수여야 합니다.");
        }
        if (command.totalQuantity() < 0) {
            throw new IllegalArgumentException("총 재고 수량은 0 이상이어야 합니다.");
        }
    }

    private void ensureActive(final Inventory inventory) {
        if (inventory.getStatus() != InventoryStatus.ACTIVE) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_ACTIVE);
        }
    }

    private void ensureQuantityCoversReservations(final Inventory inventory, final int totalQuantity) {
        if (totalQuantity < inventory.getReservedQuantity()) {
            throw new BusinessException(InventoryErrorCode.RESERVED_QUANTITY_EXCEEDED);
        }
    }
}
