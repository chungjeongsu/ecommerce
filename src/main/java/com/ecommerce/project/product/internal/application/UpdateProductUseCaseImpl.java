package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.UpdateProductCommand;
import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.application.usecase.UpdateProductUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import lombok.RequiredArgsConstructor;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UpdateProductUseCaseImpl implements UpdateProductUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public UpdateProductResult execute(final UpdateProductCommand command) {
        ensureCommand(command);
        ensureAuthorized(command.sellerId());

        Product product = findProduct(command.productId());
        ensureProductOwner(product, command.sellerId());
        ensureProductNameNotDuplicated(product, command.name());

        product.changeInformation(
                resolveValue(command.name(), product.getName()),
                resolveValue(command.description(), product.getDescription())
        );

        saveProduct(product);
        return toResult(product);
    }

    private void ensureCommand(final UpdateProductCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())) {
            throw new BusinessException(ProductErrorCode.INVALID_UPDATE_REQUEST);
        }
        if (command.name().isUndefined() && command.description().isUndefined()) {
            throw new BusinessException(ProductErrorCode.INVALID_UPDATE_REQUEST);
        }
        if (command.name().isNull()) {
            throw new BusinessException(ProductErrorCode.INVALID_UPDATE_REQUEST);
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

    private Product findProduct(final Long productId) {
        return productRepository.findForChange(productId)
                .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
    }

    private void ensureProductOwner(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
    }

    private void ensureProductNameNotDuplicated(
            final Product product,
            final JsonNullable<String> name
    ) {
        if (name.isPresent()
                && productRepository.existsBySellerIdAndNameAndIdNot(
                        product.getSellerId(), name.get(), product.getId())) {
            throw new BusinessException(ProductErrorCode.PRODUCT_NAME_DUPLICATED);
        }
    }

    private String resolveValue(final JsonNullable<String> value, final String currentValue) {
        return value.isPresent() ? value.get() : currentValue;
    }

    private void saveProduct(final Product product) {
        try {
            productRepository.saveAndFlush(product);
        } catch (DataIntegrityViolationException exception) {
            if (isProductNameConstraintViolation(exception)) {
                throw new BusinessException(ProductErrorCode.PRODUCT_NAME_DUPLICATED);
            }
            throw exception;
        }
    }

    private boolean isProductNameConstraintViolation(final DataIntegrityViolationException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause.getMessage() != null && cause.getMessage().contains("uk_product_seller_name")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private UpdateProductResult toResult(final Product product) {
        return new UpdateProductResult(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getStatus()
        );
    }
}
