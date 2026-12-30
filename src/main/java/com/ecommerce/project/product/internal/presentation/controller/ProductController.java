package com.ecommerce.project.product.internal.presentation.controller;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import jakarta.validation.ConstraintViolationException;

import com.ecommerce.project.product.internal.application.result.AddOptionResult;
import com.ecommerce.project.product.internal.application.result.AddOptionValueResult;
import com.ecommerce.project.product.internal.application.result.AddVariantResult;
import com.ecommerce.project.product.internal.application.result.CreateProductResult;
import com.ecommerce.project.product.internal.application.result.DeleteOptionValueResult;
import com.ecommerce.project.product.internal.application.result.DeleteOptionResult;
import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;
import com.ecommerce.project.product.internal.application.result.DeleteProductResult;
import com.ecommerce.project.product.internal.application.result.RenameOptionResult;
import com.ecommerce.project.product.internal.application.result.RenameOptionValueResult;
import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.application.usecase.AddOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.AddOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.AddVariantUseCase;
import com.ecommerce.project.product.internal.application.usecase.CreateProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteVariantUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.UpdateProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.UpdateVariantPriceUseCase;
import com.ecommerce.project.product.internal.presentation.request.AddOptionReq;
import com.ecommerce.project.product.internal.presentation.request.AddOptionValueReq;
import com.ecommerce.project.product.internal.presentation.request.AddVariantReq;
import com.ecommerce.project.product.internal.presentation.request.CreateProductReq;
import com.ecommerce.project.product.internal.presentation.request.DeleteOptionValueReq;
import com.ecommerce.project.product.internal.presentation.request.DeleteOptionReq;
import com.ecommerce.project.product.internal.presentation.request.DeleteVariantReq;
import com.ecommerce.project.product.internal.presentation.request.DeleteProductReq;
import com.ecommerce.project.product.internal.presentation.request.RenameOptionReq;
import com.ecommerce.project.product.internal.presentation.request.RenameOptionValueReq;
import com.ecommerce.project.product.internal.presentation.request.UpdateProductReq;
import com.ecommerce.project.product.internal.presentation.request.UpdateVariantPriceReq;
import com.ecommerce.project.product.internal.presentation.response.AddOptionRes;
import com.ecommerce.project.product.internal.presentation.response.AddOptionValueRes;
import com.ecommerce.project.product.internal.presentation.response.AddVariantRes;
import com.ecommerce.project.product.internal.presentation.response.CreateProductRes;
import com.ecommerce.project.product.internal.presentation.response.DeleteOptionValueRes;
import com.ecommerce.project.product.internal.presentation.response.DeleteOptionRes;
import com.ecommerce.project.product.internal.presentation.response.DeleteVariantRes;
import com.ecommerce.project.product.internal.presentation.response.DeleteProductRes;
import com.ecommerce.project.product.internal.presentation.response.RenameOptionRes;
import com.ecommerce.project.product.internal.presentation.response.RenameOptionValueRes;
import com.ecommerce.project.product.internal.presentation.response.UpdateProductRes;
import com.ecommerce.project.product.internal.presentation.response.UpdateVariantPriceRes;
import com.ecommerce.project.product.internal.application.result.RestoreProductResult;
import com.ecommerce.project.product.internal.application.usecase.RestoreProductUseCase;
import com.ecommerce.project.product.internal.presentation.request.RestoreProductReq;
import com.ecommerce.project.product.internal.presentation.response.RestoreProductRes;
import com.ecommerce.project.product.internal.application.result.RestoreVariantResult;
import com.ecommerce.project.product.internal.application.usecase.RestoreVariantUseCase;
import com.ecommerce.project.product.internal.presentation.request.RestoreVariantReq;
import com.ecommerce.project.product.internal.presentation.response.RestoreVariantRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProductController {

    private final AddOptionUseCase addOptionUseCase;

    private final AddOptionValueUseCase addOptionValueUseCase;

    private final AddVariantUseCase addVariantUseCase;

    private final DeleteOptionValueUseCase deleteOptionValueUseCase;

    private final DeleteOptionUseCase deleteOptionUseCase;

    private final DeleteVariantUseCase deleteVariantUseCase;

    private final DeleteProductUseCase deleteProductUseCase;

    private final RenameOptionUseCase renameOptionUseCase;

    private final RenameOptionValueUseCase renameOptionValueUseCase;

    private final CreateProductUseCase createProductUseCase;

    private final UpdateProductUseCase updateProductUseCase;

    private final UpdateVariantPriceUseCase updateVariantPriceUseCase;



    private final RestoreProductUseCase restoreProductUseCase;

    private final RestoreVariantUseCase restoreVariantUseCase;

    @PostMapping("/products/{productId}/restore")
    public RestoreProductRes restoreProduct(@PathVariable final Long productId,
            @Valid @RequestBody final RestoreProductReq request) {
        try {
            RestoreProductResult result = restoreProductUseCase.execute(request.toCommand(productId));
            return RestoreProductRes.from(result);
        } catch (ConstraintViolationException exception) {
            throw new BusinessException(
                    ProductErrorCode.INVALID_PRODUCT_STATUS_CHANGE_REQUEST);
        }
    }


    @PostMapping("/variants/{variantId}/restore")
    public RestoreVariantRes restoreVariant(@PathVariable final Long variantId,
            @Valid @RequestBody final RestoreVariantReq request) {
        try {
            RestoreVariantResult result = restoreVariantUseCase.execute(request.toCommand(variantId));
            return RestoreVariantRes.from(result);
        } catch (ConstraintViolationException exception) {
            throw new BusinessException(
                    ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST);
        }
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateProductRes create(@Valid @RequestBody final CreateProductReq request) {
        CreateProductResult result = createProductUseCase.execute(request.toCommand());
        return CreateProductRes.from(result);
    }

    @PostMapping("/products/{productId}/options")
    @ResponseStatus(HttpStatus.CREATED)
    public AddOptionRes addOption(
            @PathVariable final Long productId,
            @Valid @RequestBody final AddOptionReq request
    ) {
        AddOptionResult result = addOptionUseCase.execute(request.toCommand(productId));
        return AddOptionRes.from(result);
    }

    @PostMapping("/products/{productId}/options/{optionId}/values")
    @ResponseStatus(HttpStatus.CREATED)
    public AddOptionValueRes addOptionValue(
            @PathVariable final Long productId,
            @PathVariable final Long optionId,
            @Valid @RequestBody final AddOptionValueReq request
    ) {
        AddOptionValueResult result = addOptionValueUseCase.execute(request.toCommand(productId, optionId));
        return AddOptionValueRes.from(result);
    }

    @PostMapping("/products/{productId}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    public AddVariantRes addVariant(
            @PathVariable final Long productId,
            @Valid @RequestBody final AddVariantReq request
    ) {
        AddVariantResult result = addVariantUseCase.execute(request.toCommand(productId));
        return AddVariantRes.from(result);
    }

    @DeleteMapping("/products/{productId}/options/{optionId}/values/{valueId}")
    public DeleteOptionValueRes deleteOptionValue(
            @PathVariable final Long productId,
            @PathVariable final Long optionId,
            @PathVariable final Long valueId,
            @Valid @RequestBody final DeleteOptionValueReq request
    ) {
        DeleteOptionValueResult result = deleteOptionValueUseCase.execute(
                request.toCommand(productId, optionId, valueId));
        return DeleteOptionValueRes.from(result);
    }

    @DeleteMapping("/products/{productId}/options/{optionId}")
    public DeleteOptionRes deleteOption(
            @PathVariable final Long productId,
            @PathVariable final Long optionId,
            @Valid @RequestBody final DeleteOptionReq request
    ) {
        DeleteOptionResult result = deleteOptionUseCase.execute(request.toCommand(productId, optionId));
        return DeleteOptionRes.from(result);
    }

    @DeleteMapping("/variants/{variantId}")
    public DeleteVariantRes deleteVariant(
            @PathVariable final Long variantId,
            @Valid @RequestBody final DeleteVariantReq request
    ) {
        DeleteVariantResult result = deleteVariantUseCase.execute(request.toCommand(variantId));
        return DeleteVariantRes.from(result);
    }

    @DeleteMapping("/products/{productId}")
    public DeleteProductRes deleteProduct(
            @PathVariable final Long productId,
            @Valid @RequestBody final DeleteProductReq request
    ) {
        DeleteProductResult result = deleteProductUseCase.execute(request.toCommand(productId));
        return DeleteProductRes.from(result);
    }

    @PatchMapping("/products/{productId}/options/{optionId}")
    public RenameOptionRes renameOption(
            @PathVariable final Long productId,
            @PathVariable final Long optionId,
            @Valid @RequestBody final RenameOptionReq request
    ) {
        RenameOptionResult result = renameOptionUseCase.execute(request.toCommand(productId, optionId));
        return RenameOptionRes.from(result);
    }

    @PatchMapping("/products/{productId}/options/{optionId}/values/{valueId}")
    public RenameOptionValueRes renameOptionValue(
            @PathVariable final Long productId,
            @PathVariable final Long optionId,
            @PathVariable final Long valueId,
            @Valid @RequestBody final RenameOptionValueReq request
    ) {
        RenameOptionValueResult result = renameOptionValueUseCase.execute(
                request.toCommand(productId, optionId, valueId));
        return RenameOptionValueRes.from(result);
    }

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
