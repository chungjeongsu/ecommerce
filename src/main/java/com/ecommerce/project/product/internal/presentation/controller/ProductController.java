package com.ecommerce.project.product.internal.presentation.controller;

import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.application.usecase.UpdateProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.UpdateVariantPriceUseCase;
import com.ecommerce.project.product.internal.presentation.request.UpdateProductReq;
import com.ecommerce.project.product.internal.presentation.request.UpdateVariantPriceReq;
import com.ecommerce.project.product.internal.presentation.response.UpdateProductRes;
import com.ecommerce.project.product.internal.presentation.response.UpdateVariantPriceRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProductController {

    private final UpdateProductUseCase updateProductUseCase;

    private final UpdateVariantPriceUseCase updateVariantPriceUseCase;

    @PatchMapping("/products/{productId}")
    public UpdateProductRes update(
            @PathVariable final Long productId,
            @Valid @RequestBody final UpdateProductReq request
    ) {
        UpdateProductResult result = updateProductUseCase.execute(request.toCommand(productId));
        return UpdateProductRes.from(result);
    }

    @PatchMapping("/variants/{variantId}/price")
    public UpdateVariantPriceRes updateVariantPrice(
            @PathVariable final Long variantId,
            @Valid @RequestBody final UpdateVariantPriceReq request
    ) {
        UpdateVariantPriceResult result = updateVariantPriceUseCase.execute(request.toCommand(variantId));
        return UpdateVariantPriceRes.from(result);
    }
}
