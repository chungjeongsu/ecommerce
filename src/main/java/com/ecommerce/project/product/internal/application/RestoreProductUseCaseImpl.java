package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RestoreProductCommand;
import com.ecommerce.project.product.internal.application.result.RestoreProductResult;
import com.ecommerce.project.product.internal.application.usecase.RestoreProductUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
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
public class RestoreProductUseCaseImpl implements RestoreProductUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public RestoreProductResult execute(final RestoreProductCommand command) {
        authorizeSeller(command.sellerId()); // 활성 판매자 확인
        Product product = findProductForChange(command.productId()); // Product 루트 잠금 및 조회
        ensureProductCanBeRestored(product, command.sellerId()); // 소유권과 삭제 상태 확인
        product.restore();
        productRepository.saveAndFlush(product);
        return toResult(product);
    }

    private void authorizeSeller(final Long sellerId) {
        var authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(sellerId));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(ProductErrorCode.SELLER_NOT_AUTHORIZED);
        }
    }

    private Product findProductForChange(final Long productId) {
        return productRepository.findForChange(productId)
                .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
    }

    private void ensureProductCanBeRestored(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
        if (product.getStatus() != ProductStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT);
        }
    }

    private RestoreProductResult toResult(final Product product) {
        return new RestoreProductResult(product.getId(), product.getStatus());
    }
}
