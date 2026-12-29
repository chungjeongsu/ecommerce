package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RenameOptionCommand;
import com.ecommerce.project.product.internal.application.result.RenameOptionResult;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionUseCase;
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
public class RenameOptionUseCaseImpl implements RenameOptionUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public RenameOptionResult execute(final RenameOptionCommand command) {
        if (command == null || !isPositive(command.sellerId())
                || !isPositive(command.productId()) || !isPositive(command.optionId())
                || command.name() == null) {
            throw new BusinessException(ProductErrorCode.INVALID_RENAME_OPTION_REQUEST);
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
            product.changeOptionName(option, command.name());
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.OPTION_NAME_DUPLICATED);
        }

        Product saved = productRepository.saveAndFlush(product);
        Option savedOption = findOption(saved, command.optionId());
        return new RenameOptionResult(savedOption.getId(), savedOption.getName());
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
