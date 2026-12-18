package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.GetOrderableVariantCommand;
import com.ecommerce.project.product.internal.application.result.GetOrderableVariantResult;
import com.ecommerce.project.product.internal.application.usecase.GetOrderableVariantUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetOrderableVariantUseCaseImpl implements GetOrderableVariantUseCase {
    private final ProductRepository productRepository;

    @Override
    @Transactional(readOnly = true)
    public GetOrderableVariantResult execute(final GetOrderableVariantCommand command) {
        if (command == null || command.variantId() == null || command.variantId() <= 0) {
            throw new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND);
        }
        Product product = productRepository.findByVariantIdForChange(command.variantId())
                .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        Variant variant = product.getVariants().stream()
                .filter(candidate -> command.variantId().equals(candidate.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        if (!product.isOrderableVariant(variant)) {
            throw new BusinessException(ProductErrorCode.VARIANT_NOT_ORDERABLE);
        }
        return new GetOrderableVariantResult(
                product.getId(),
                variant.getId(),
                product.getName(),
                variant.getPrice(),
                variant.getOptionValues().stream()
                        .map(value -> new GetOrderableVariantResult.OptionSelection(
                                value.getOption().getName(), value.getName()))
                        .toList()
        );
    }
}
