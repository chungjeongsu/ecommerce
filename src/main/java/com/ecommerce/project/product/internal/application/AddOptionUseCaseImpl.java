package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.AddOptionCommand;
import com.ecommerce.project.product.internal.application.result.AddOptionResult;
import com.ecommerce.project.product.internal.application.usecase.AddOptionUseCase;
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
public class AddOptionUseCaseImpl implements AddOptionUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public AddOptionResult execute(final AddOptionCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.productId() == null || command.productId() <= 0
                || command.values() == null || command.values().isEmpty()
                || command.values().stream().anyMatch(value -> value == null)) {
            throw new BusinessException(ProductErrorCode.INVALID_ADD_OPTION_REQUEST);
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
        Option option;
        try {
            option = product.addOption(command.name(), command.values().toArray(String[]::new));
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.OPTION_CONFLICT);
        }
        Product saved = productRepository.saveAndFlush(product);
        Option savedOption = saved.getOptions().stream()
                .filter(candidate -> candidate.getName().equals(option.getName()))
                .findFirst()
                .orElseThrow();
        return new AddOptionResult(savedOption.getId(), savedOption.getName(), savedOption.getOptionValues().stream()
                .map(value -> new AddOptionResult.Value(value.getId(), value.getName())).toList());
    }
}
