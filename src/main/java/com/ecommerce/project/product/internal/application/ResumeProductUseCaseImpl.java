package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.command.ResumeProductCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.result.ResumeProductResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.application.usecase.ResumeProductUseCase;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ResumeProductUseCaseImpl implements ResumeProductUseCase {
    private final ChangeProductStatusUseCase changeProductStatusUseCase;

    @Override
    @Transactional
    public ResumeProductResult execute(final ResumeProductCommand command) {
        if (command == null) {
            throw new BusinessException(ProductErrorCode.INVALID_PRODUCT_STATUS_CHANGE_REQUEST);
        }
        ChangeProductStatusResult result = changeProductStatusUseCase.execute(
                new ChangeProductStatusCommand(command.sellerId(), command.productId(), ProductStatus.ON_SALE));
        return new ResumeProductResult(result.productId(), result.status());
    }
}
