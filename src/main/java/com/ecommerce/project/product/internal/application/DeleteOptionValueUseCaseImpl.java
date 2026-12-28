package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.DeleteOptionValueCommand;
import com.ecommerce.project.product.internal.application.result.DeleteOptionValueResult;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionValueUseCase;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.OptionValue;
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
public class DeleteOptionValueUseCaseImpl implements DeleteOptionValueUseCase {
    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public DeleteOptionValueResult execute(final DeleteOptionValueCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())
                || !isPositive(command.optionId()) || !isPositive(command.valueId())) {
            throw new BusinessException(ProductErrorCode.INVALID_DELETE_OPTION_VALUE_REQUEST);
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
        OptionValue value = option.getOptionValues().stream()
                .filter(candidate -> command.valueId().equals(candidate.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.OPTION_VALUE_NOT_FOUND));
        if (product.getVariants().stream().anyMatch(variant -> variant.getOptionValues().contains(value))) {
            throw new BusinessException(ProductErrorCode.OPTION_VALUE_IN_USE);
        }
        if (option.getOptionValues().size() == 1) {
            throw new BusinessException(ProductErrorCode.LAST_OPTION_VALUE);
        }
        product.removeOptionValue(value);
        productRepository.saveAndFlush(product);
        return new DeleteOptionValueResult(command.valueId());
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }
}
