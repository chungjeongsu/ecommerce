package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.CreateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.CreateInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class CreateInventoryUseCaseImpl implements CreateInventoryUseCase {
    private final InventoryRepository inventoryRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final GetInventoryVariantApi getInventoryVariantApi;

    @Override
    @Transactional
    public CreateInventoryResult execute(final CreateInventoryCommand command) {
        if (!isPositive(command.sellerId()) || !isPositive(command.variantId())) {
            throw new IllegalArgumentException("재고 생성 요청의 판매자와 Variant ID는 양수여야 합니다.");
        }
        if (command.totalQuantity() < 0) {
            throw new IllegalArgumentException("총 재고 수량은 0 이상이어야 합니다.");
        }
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(InventoryErrorCode.SELLER_NOT_AUTHORIZED);
        }
        GetInventoryVariantRes variant = getInventoryVariantApi.execute(new GetInventoryVariantReq(command.variantId()));
        if (!command.sellerId().equals(variant.sellerId())) {
            throw new BusinessException(InventoryErrorCode.VARIANT_OWNER_MISMATCH);
        }
        if (inventoryRepository.findByVariantId(command.variantId()).isPresent()) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_ALREADY_EXISTS);
        }
        if (variant.productDeleted() || variant.variantDeleted()) {
            throw new BusinessException(InventoryErrorCode.VARIANT_NOT_ACTIVE);
        }
        InventoryStatus status = InventoryStatus.ACTIVE;
        Inventory inventory = Inventory.of(command.variantId(), command.totalQuantity(), status);
        try {
            Inventory saved = inventoryRepository.saveAndFlush(inventory);
            return new CreateInventoryResult(saved.getId(), saved.getTotalQuantity(), saved.getStatus());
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
