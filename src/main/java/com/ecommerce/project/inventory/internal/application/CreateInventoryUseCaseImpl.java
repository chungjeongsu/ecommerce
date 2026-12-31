package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.CreateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.CreateInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class CreateInventoryUseCaseImpl implements CreateInventoryUseCase {

    private final InventoryRepository inventoryRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final LockProductVariantsApi lockProductVariantsApi;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreateInventoryResult execute(final CreateInventoryCommand command) {
        ensureValidCommand(command);

        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        ensureSellerAuthorized(authorization);

        var variant = lockProductVariantsApi.execute(new LockProductVariantsReq(List.of(command.variantId())))
                .variants().getFirst();
        ensureSellerOwnsVariant(command.sellerId(), variant.sellerId());
        ensureVariantNotDeleted(variant);
        ensureInventoryNotExists(command.variantId());

        Inventory inventory = Inventory.of(command.variantId(), command.totalQuantity());
        Inventory savedInventory = saveInventory(inventory);

        return CreateInventoryResult.from(savedInventory);
    }

    private void ensureValidCommand(final CreateInventoryCommand command) {
        if (!isPositive(command.sellerId()) || !isPositive(command.variantId())) {
            throw new IllegalArgumentException("재고 생성 요청의 판매자와 Variant ID는 양수여야 합니다.");
        }
        if (command.totalQuantity() < 0) {
            throw new IllegalArgumentException("총 재고 수량은 0 이상이어야 합니다.");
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

    private void ensureInventoryNotExists(final Long variantId) {
        if (inventoryRepository.findByVariantId(variantId).isPresent()) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_ALREADY_EXISTS);
        }
    }

    private Inventory saveInventory(final Inventory inventory) {
        try {
            return inventoryRepository.saveAndFlush(inventory);
        } catch (DataIntegrityViolationException exception) {
            if (isVariantUniqueViolation(exception)) {
                throw new BusinessException(InventoryErrorCode.INVENTORY_ALREADY_EXISTS);
            }
            throw exception;
        }
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }

    private boolean isVariantUniqueViolation(final Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains("uk_inventory_variant")) {
                return true;
            }
        }
        return false;
    }
}
