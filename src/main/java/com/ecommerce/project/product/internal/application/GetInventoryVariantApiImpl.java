package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetInventoryVariantApiImpl implements GetInventoryVariantApi {
    private final ProductRepository productRepository;

    @Override
    @Transactional(readOnly = true)
    public GetInventoryVariantRes execute(final GetInventoryVariantReq request) {
        Long variantId = request == null ? null : request.variantId();
        if (variantId == null || variantId <= 0) {
            throw new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND);
        }
        Product product = productRepository.findByVariantId(variantId)
                .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        Variant variant = product.getVariants().stream()
                .filter(candidate -> variantId.equals(candidate.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        return new GetInventoryVariantRes(product.getSellerId(), product.isOnSale(), variant.isActive());
    }
}
