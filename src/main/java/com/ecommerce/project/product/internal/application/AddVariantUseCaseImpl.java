package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.product.internal.application.command.AddVariantCommand;
import com.ecommerce.project.product.internal.application.result.AddVariantResult;
import com.ecommerce.project.product.internal.application.usecase.AddVariantUseCase;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.domain.OptionValue;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AddVariantUseCaseImpl implements AddVariantUseCase {

    private final ProductRepository productRepository;
    private final AuthorizeSellerApi authorizeSellerApi;

    @Override
    @Transactional
    public AddVariantResult execute(final AddVariantCommand command) {
        ensureCommand(command);
        AuthorizeSellerRes authorization = authorizeSellerApi.execute(new AuthorizeSellerReq(command.sellerId()));
        ensureAuthorized(authorization);
        Product product = productRepository.findForChange(command.productId())
                .orElseThrow(() -> new IllegalArgumentException("상품을 찾을 수 없습니다."));
        ensureProductOwner(product, command.sellerId());

        List<OptionValue> optionValues = product.findOptionValues(command.optionValueIds());
        try {
            product.addVariant(command.price(), optionValues);
        } catch (IllegalStateException exception) {
            throw new BusinessException(ProductErrorCode.VARIANT_COMBINATION_DUPLICATED);
        }
        Product saved = productRepository.saveAndFlush(product);
        Variant savedVariant = saved.getVariants().getLast();
        return new AddVariantResult(savedVariant.getId(), saved.getId(), savedVariant.getPrice(), savedVariant.getStatus());
    }

    private void ensureCommand(final AddVariantCommand command) {
        if (command == null || command.sellerId() == null || command.sellerId() <= 0
                || command.productId() == null || command.productId() <= 0 || command.price() < 0
                || command.optionValueIds() == null) {
            throw new IllegalArgumentException("Variant 생성 요청이 올바르지 않습니다.");
        }
    }

    private void ensureAuthorized(final AuthorizeSellerRes authorization) {
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(ProductErrorCode.SELLER_NOT_AUTHORIZED);
        }
    }

    private void ensureProductOwner(final Product product, final Long sellerId) {
        if (!product.getSellerId().equals(sellerId)) {
            throw new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH);
        }
    }
}
