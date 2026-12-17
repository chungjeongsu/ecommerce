package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeVariantStatusUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteVariantUseCase;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteVariantUseCaseImpl implements DeleteVariantUseCase {
    private final ChangeVariantStatusUseCase changeVariantStatusUseCase;

    @Override
    @Transactional
    public DeleteVariantResult execute(final DeleteVariantCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.variantId() == null || command.variantId() <= 0) {
            throw new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
        ChangeVariantStatusResult result = changeVariantStatusUseCase.execute(
                new ChangeVariantStatusCommand(command.sellerId(), command.variantId(), VariantStatus.STOPPED));
        return new DeleteVariantResult(result.variantId(), result.status());
    }
}
