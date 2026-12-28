package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RenameOptionValueCommand;
import com.ecommerce.project.product.internal.application.result.RenameOptionValueResult;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionValueUseCase;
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
public class RenameOptionValueUseCaseImpl implements RenameOptionValueUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public RenameOptionValueResult execute(final RenameOptionValueCommand command) {
        if (command == null || !isPositive(command.sellerId()) || !isPositive(command.productId())
                || !isPositive(command.optionId()) || !isPositive(command.valueId()) || command.name() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_RENAME_OPTION_VALUE_REQUEST);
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
        OptionValue value = findValue(option, command.valueId());
        try {
            product.changeOptionValueName(value, command.name());
        } catch (IllegalStateException exception) {
            if (product.getVariants().stream().anyMatch(variant -> variant.getOptionValues().contains(value))) {
                throw new BusinessException(ProductErrorCode.OPTION_VALUE_IN_USE);
            }
            throw new BusinessException(ProductErrorCode.OPTION_VALUE_NAME_DUPLICATED);
        }
        Product saved = productRepository.saveAndFlush(product);
        OptionValue savedValue = findValue(findOption(saved, command.optionId()), command.valueId());
        return new RenameOptionValueResult(savedValue.getId(), savedValue.getName());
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

    private OptionValue findValue(final Option option, final Long valueId) {
        return option.getOptionValues().stream()
                .filter(value -> valueId.equals(value.getId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ProductErrorCode.OPTION_VALUE_NOT_FOUND));
    }
}
