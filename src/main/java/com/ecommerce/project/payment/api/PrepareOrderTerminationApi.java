package com.ecommerce.project.payment.api;

import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes;

/** 호출자는 트랜잭션 안에서 주문을 먼저 잠근 후 호출해야 한다. */
public interface PrepareOrderTerminationApi {
    PrepareOrderTerminationRes prepare(PrepareOrderTerminationReq request);
}
