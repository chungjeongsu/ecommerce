package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.DeleteOptionCommand;
import com.ecommerce.project.product.internal.application.result.DeleteOptionResult;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionUseCase;
import com.ecommerce.project.product.internal.domain.Option;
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
public class DeleteOptionUseCaseImpl implements DeleteOptionUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public DeleteOptionResult execute(final DeleteOptionCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())
                || !isPositive(command.optionId())) {
            throw new BusinessException(ProductErrorCode.INVALID_DELETE_OPTION_REQUEST);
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
        Option option = product.getOptions().stream()
                .filter(candidate -> command.optionId().equals(candidate.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.OPTION_NOT_FOUND));
        try {
            product.removeOption(option);
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.OPTION_IN_USE);
        }
        productRepository.saveAndFlush(product);
        return new DeleteOptionResult(command.optionId());
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }
}
