package com.ecommerce.project.product.api;

import com.ecommerce.project.product.api.request.GetOrderableVariantReq;
import com.ecommerce.project.product.api.response.GetOrderableVariantRes;

public interface GetOrderableVariantApi {
    GetOrderableVariantRes execute(GetOrderableVariantReq request);
}
