package com.ecommerce.project.product.api;

import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes;

/** 호출자의 트랜잭션이 끝날 때까지 Product 루트 잠금을 유지한다. */
public interface LockProductVariantsApi {
    LockProductVariantsRes execute(LockProductVariantsReq request);
}
