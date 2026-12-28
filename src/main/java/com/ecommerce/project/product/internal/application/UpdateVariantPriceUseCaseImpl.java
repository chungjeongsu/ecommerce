package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.UpdateVariantPriceCommand;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.application.usecase.UpdateVariantPriceUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UpdateVariantPriceUseCaseImpl implements UpdateVariantPriceUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public UpdateVariantPriceResult execute(final UpdateVariantPriceCommand command) {
        ensureCommand(command);
        ensureAuthorized(command.sellerId());

        Product product = findProduct(command.variantId());
        ensureProductOwner(product, command.sellerId());

        Variant variant = findVariant(product, command.variantId());
        product.changeVariantPrice(variant, command.price());
        productRepository.saveAndFlush(product);

        return new UpdateVariantPriceResult(
                variant.getId(),
                variant.getPrice(),
                variant.getStatus()
        );
    }

    private void ensureCommand(final UpdateVariantPriceCommand command) {
        if (command == null
                || !isPositive(command.sellerId())
                || !isPositive(command.variantId())
                || command.price() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_PRICE_UPDATE_REQUEST);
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
}
