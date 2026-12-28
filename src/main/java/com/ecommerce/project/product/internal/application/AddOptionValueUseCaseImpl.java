package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.AddOptionValueCommand;
import com.ecommerce.project.product.internal.application.result.AddOptionValueResult;
import com.ecommerce.project.product.internal.application.usecase.AddOptionValueUseCase;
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
public class AddOptionValueUseCaseImpl implements AddOptionValueUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public AddOptionValueResult execute(final AddOptionValueCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())
                || !isPositive(command.optionId()) || command.name() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_ADD_OPTION_VALUE_REQUEST);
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
        Option option = findOption(product, command.optionId());
        try {
            product.addOptionValue(option, command.name());
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.OPTION_VALUE_NAME_DUPLICATED);
        }
        Product saved = productRepository.saveAndFlush(product);
        Option savedOption = findOption(saved, command.optionId());
        OptionValue added = savedOption.getOptionValues().stream()
                .filter(value -> value.getName().equals(command.name()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("저장된 옵션값을 찾을 수 없습니다."));
        return new AddOptionValueResult(added.getId(), added.getName());
    }

    private boolean isPositive(final Long value) {
        return value != null && value > 0;
    }

    private Option findOption(final Product product, final Long optionId) {
        return product.getOptions().stream()
                .filter(option -> optionId.equals(option.getId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ProductErrorCode.OPTION_NOT_FOUND));
    }
}
