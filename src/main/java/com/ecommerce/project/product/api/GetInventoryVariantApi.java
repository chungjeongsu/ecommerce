package com.ecommerce.project.product.api;

import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;

public interface GetInventoryVariantApi {
    GetInventoryVariantRes execute(GetInventoryVariantReq request);
}
