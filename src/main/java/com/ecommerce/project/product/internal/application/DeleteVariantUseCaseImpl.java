package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;
import com.ecommerce.project.product.internal.application.usecase.DeleteVariantUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteVariantUseCaseImpl implements DeleteVariantUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final StartClosingInventoryApi startClosingInventoryApi;

    @Override
    @Transactional
    public DeleteVariantResult execute(final DeleteVariantCommand command) {
        validateCommand(command); // 입력 검증
        authorizeSeller(command.sellerId()); // 활성 판매자 확인
        Product product = findProductByVariantForChange(command.variantId()); // Product 루트 잠금 및 조회
        ensureSellerCanDeleteVariant(product, command.sellerId()); // 소유권과 삭제 상태 확인
        Variant variant = findDeletableVariant(product, command.variantId()); // 대상 관계와 삭제 상태 확인
        closeConnectedInventories(variant); // 연결 재고 마감
        product.deleteVariant(variant);
        productRepository.saveAndFlush(product);
        return toResult(variant);
    }

    private void validateCommand(final DeleteVariantCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.variantId() == null || command.variantId() <= 0) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
    }

    private void authorizeSeller(final Long sellerId) {
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(sellerId));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(ProductErrorCode.SELLER_NOT_AUTHORIZED);
        }
    }

    private Product findProductByVariantForChange(final Long variantId) {
        return productRepository.findByVariantIdForChange(variantId)
                .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
    }

    private void ensureSellerCanDeleteVariant(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
        if (product.getStatus() == ProductStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.PRODUCT_DELETED);
        }
    }

    private Variant findDeletableVariant(final Product product, final Long variantId) {
        Variant variant = product.getVariants().stream().filter(v -> variantId.equals(v.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        if (variant.getStatus() == VariantStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
        return variant;
    }

    private void closeConnectedInventories(final Variant variant) {
        var variantIds = java.util.List.of(variant.getId());
        try {
            if (!variantIds.isEmpty()) startClosingInventoryApi.execute(new StartClosingInventoryReq(variantIds));
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.INVENTORY_CLOSING_FAILED);
        }
    }

    private DeleteVariantResult toResult(final Variant variant) {
        return new DeleteVariantResult(variant.getId(), variant.getStatus());
    }
}
