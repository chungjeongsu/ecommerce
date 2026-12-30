package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RestoreVariantCommand;
import com.ecommerce.project.product.internal.application.result.RestoreVariantResult;
import com.ecommerce.project.product.internal.application.usecase.RestoreVariantUseCase;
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
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

@Service
@Validated
@RequiredArgsConstructor
public class RestoreVariantUseCaseImpl implements RestoreVariantUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public RestoreVariantResult execute(final RestoreVariantCommand command) {
        authorizeSeller(command.sellerId()); // 활성 판매자 확인
        Product product = findProductByVariantForChange(command.variantId()); // Product 루트 잠금 및 조회
        ensureSellerCanRestoreVariant(product, command.sellerId()); // 소유권과 삭제 상태 확인
        Variant variant = findRestorableVariant(product, command.variantId()); // 대상 관계와 삭제 상태 확인
        product.restoreVariant(variant);
        productRepository.saveAndFlush(product);
        return toResult(variant);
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

    private void ensureSellerCanRestoreVariant(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
        if (product.getStatus() == ProductStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.PRODUCT_DELETED);
        }
    }

    private Variant findRestorableVariant(final Product product, final Long variantId) {
        Variant variant = product.getVariants().stream().filter(v -> variantId.equals(v.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        if (variant.getStatus() != VariantStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
        return variant;
    }

    private RestoreVariantResult toResult(final Variant variant) {
        return new RestoreVariantResult(variant.getId(), variant.getStatus());
    }
}
