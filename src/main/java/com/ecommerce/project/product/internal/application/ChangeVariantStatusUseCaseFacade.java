package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChangeVariantStatusUseCaseFacade extends ChangeVariantStatusUseCaseImpl {
    private final StartClosingInventoryApi startClosingInventoryApi;

    public ChangeVariantStatusUseCaseFacade(
            final ProductRepository productRepository,
            final AuthorizeSellerApi authorizeSellerApi,
            final StartClosingInventoryApi startClosingInventoryApi
    ) {
        super(productRepository, authorizeSellerApi);
        this.startClosingInventoryApi = startClosingInventoryApi;
    }

    @Override
    @Transactional
    public ChangeVariantStatusResult execute(final ChangeVariantStatusCommand command) {
        validateForChange(command);
        if (command.status() == VariantStatus.STOPPED) {
            try {
                startClosingInventoryApi.execute(new StartClosingInventoryReq(command.variantId()));
            } catch (IllegalStateException exception) {
                throw new BusinessException(ProductErrorCode.INVENTORY_CLOSING_FAILED);
            }
        }
        return super.execute(command);
    }
}
