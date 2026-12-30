package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.domain.Product;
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
public class ChangeProductStatusUseCaseImpl implements ChangeProductStatusUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public ChangeProductStatusResult execute(final ChangeProductStatusCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())
                || command.status() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_PRODUCT_STATUS_CHANGE_REQUEST);
        }
        AuthorizeSellerRes authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(ProductErrorCode.SELLER_NOT_AUTHORIZED);
        }
        Product product = productRepository.findForChange(command.productId())
                .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
        if (!product.getSellerId().equals(command.sellerId())) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
        try {
            if (command.status() == com.ecommerce.project.product.internal.domain.ProductStatus.DELETED) {
                product.delete();
            } else {
                product.restore();
            }
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT);
        }
        Product saved = productRepository.saveAndFlush(product);
        return new ChangeProductStatusResult(saved.getId(), saved.getStatus());
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }
}
