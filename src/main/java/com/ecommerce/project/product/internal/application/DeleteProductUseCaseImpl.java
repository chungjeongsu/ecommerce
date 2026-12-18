package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.result.DeleteProductResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteProductUseCaseImpl implements DeleteProductUseCase {
    private final ChangeProductStatusUseCase changeProductStatusUseCase;

    @Override
    @Transactional
    public DeleteProductResult execute(final DeleteProductCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.productId() == null || command.productId() <= 0) {
            throw new BusinessException(ProductErrorCode.INVALID_PRODUCT_STATUS_CHANGE_REQUEST);
        }
        ChangeProductStatusResult result = changeProductStatusUseCase.execute(
                new ChangeProductStatusCommand(command.sellerId(), command.productId(), ProductStatus.STOPPED));
        return new DeleteProductResult(result.productId(), result.status());
    }
}
