package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeVariantStatusUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class ChangeVariantStatusUseCaseImpl implements ChangeVariantStatusUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public ChangeVariantStatusResult execute(final ChangeVariantStatusCommand command) {
        ensureCommand(command);
        ensureAuthorized(command.sellerId());

        Product product = findProduct(command.variantId());
        ensureProductOwner(product, command.sellerId());

        Variant variant = findVariant(product, command.variantId());
        changeVariantStatus(product, variant, command.status());
        productRepository.saveAndFlush(product);

        return new ChangeVariantStatusResult(variant.getId(), variant.getStatus());
    }

    void validateForChange(final ChangeVariantStatusCommand command) {
        ensureCommand(command);
        ensureAuthorized(command.sellerId());
        Product product = findProduct(command.variantId());
        ensureProductOwner(product, command.sellerId());
        Variant variant = findVariant(product, command.variantId());
        if (variant.getStatus() == command.status()) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
    }

    private void ensureCommand(final ChangeVariantStatusCommand command) {
        if (command == null
                || !isPositive(command.sellerId())
                || !isPositive(command.variantId())
                || command.status() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }

    private void ensureAuthorized(final Long sellerId) {
        AuthorizeSellerRes authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(sellerId));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(ProductErrorCode.SELLER_NOT_AUTHORIZED);
        }
    }

    private Product findProduct(final Long variantId) {
        return productRepository.findByVariantIdForChange(variantId)
                .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
    }

    private void ensureProductOwner(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
    }

    private Variant findVariant(final Product product, final Long variantId) {
        return product.getVariants().stream()
                .filter(variant -> variantId.equals(variant.getId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
    }

    private void changeVariantStatus(
            final Product product,
            final Variant variant,
            final VariantStatus status
    ) {
        try {
            if (status == VariantStatus.ACTIVE) {
                product.restoreVariant(variant);
                return;
            }
            product.deleteVariant(variant);
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
    }
}
