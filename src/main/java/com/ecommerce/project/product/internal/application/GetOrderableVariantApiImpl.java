package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.product.api.GetOrderableVariantApi;
import com.ecommerce.project.product.api.request.GetOrderableVariantReq;
import com.ecommerce.project.product.api.response.GetOrderableVariantRes;
import com.ecommerce.project.product.internal.application.command.GetOrderableVariantCommand;
import com.ecommerce.project.product.internal.application.result.GetOrderableVariantResult;
import com.ecommerce.project.product.internal.application.usecase.GetOrderableVariantUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GetOrderableVariantApiImpl implements GetOrderableVariantApi {
    private final GetOrderableVariantUseCase getOrderableVariantUseCase;

    @Override
    public GetOrderableVariantRes execute(final GetOrderableVariantReq request) {
        GetOrderableVariantResult result = getOrderableVariantUseCase.execute(
                new GetOrderableVariantCommand(request == null ? null : request.variantId()));
        return new GetOrderableVariantRes(
                result.productId(),
                result.variantId(),
                result.productName(),
                result.unitPrice(),
                result.options().stream()
                        .map(option -> new GetOrderableVariantRes.OptionSelection(
                                option.optionName(), option.valueName()))
                        .toList()
        );
    }
}
