package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LockProductVariantsApiImpl implements LockProductVariantsApi {
    private final ProductRepository productRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public LockProductVariantsRes execute(final LockProductVariantsReq request) {
        ensureRequest(request);
        Map<Long, Long> owners = identifyOwners(request);
        Map<Long, Product> products = lockProducts(owners);
        return new LockProductVariantsRes(owners.entrySet().stream()
                .map(entry -> snapshot(products.get(entry.getValue()), entry.getKey())).toList());
    }

    private void ensureRequest(final LockProductVariantsReq request) {
        if (request == null || request.variantIds() == null || request.variantIds().isEmpty()
                || request.variantIds().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND);
        }
    }

    private Map<Long, Long> identifyOwners(final LockProductVariantsReq request) {
        Map<Long, Long> owners = new LinkedHashMap<>();
        for (Long variantId : request.variantIds().stream().distinct().toList()) {
            owners.put(variantId, productRepository.findProductIdByVariantId(variantId)
                    .orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND)));
        }
        return owners;
    }

    private Map<Long, Product> lockProducts(final Map<Long, Long> owners) {
        Map<Long, Product> products = new LinkedHashMap<>();
        var productIds = owners.values().stream().distinct().sorted().toList();
        for (Long id : productIds) {
            productRepository.lockRootId(id)
                    .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
        }
        for (Long id : productIds) {
            products.put(id, productRepository.findForChange(id)
                    .orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND)));
        }
        return products;
    }

    private LockProductVariantsRes.VariantInfo snapshot(final Product product, final Long variantId) {
        Variant variant = product.getVariants().stream().filter(v -> variantId.equals(v.getId()))
                .findFirst().orElseThrow(() -> new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        return new LockProductVariantsRes.VariantInfo(variantId, product.getId(), product.getSellerId(),
                product.getStatus() == ProductStatus.DELETED, variant.getStatus() == VariantStatus.DELETED,
                variant.getPrice(), product.getName(), variant.getOptionValues().stream()
                .map(v -> new LockProductVariantsRes.OptionSelection(v.getOption().getName(), v.getName())).toList());
    }
}
