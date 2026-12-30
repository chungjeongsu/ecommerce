package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.application.result.DeleteProductResult;
import com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteProductUseCaseImpl implements DeleteProductUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;
    private final StartClosingInventoryApi startClosingInventoryApi;

    @Override
    @Transactional
    public DeleteProductResult execute(final DeleteProductCommand command) {
        validateCommand(command); // 입력 검증
        authorizeSeller(command.sellerId()); // 활성 판매자 확인
        Product product = findProductForChange(command.productId()); // Product 루트 잠금 및 조회
        ensureProductCanBeDeleted(product, command.sellerId()); // 소유권과 삭제 상태 확인
        closeConnectedInventories(product); // 연결 재고 마감
        product.delete();
        productRepository.saveAndFlush(product);
        return toResult(product);
    }

    private void validateCommand(final DeleteProductCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.productId() == null || command.productId() <= 0) {
            throw new BusinessException(ProductErrorCode.INVALID_PRODUCT_STATUS_CHANGE_REQUEST);
        }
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

    private void ensureProductCanBeDeleted(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
        if (product.getStatus() == ProductStatus.DELETED) {
            throw new BusinessException(ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT);
        }
    }

    private void closeConnectedInventories(final Product product) {
        var variantIds = product.getVariants().stream().map(Variant::getId).toList();
        try {
            if (!variantIds.isEmpty()) startClosingInventoryApi.execute(new StartClosingInventoryReq(variantIds));
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.INVENTORY_CLOSING_FAILED);
        }
    }

    private DeleteProductResult toResult(final Product product) {
        return new DeleteProductResult(product.getId(), product.getStatus());
    }
}
