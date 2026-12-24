package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.GetPayableOrderReq;
import com.ecommerce.project.order.api.response.GetPayableOrderRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 결제 대상 주문을 확인한다.
 * 호출자는 반드시 트랜잭션 안에서 호출해야 하며(MANDATORY), 주문 Root 잠금은 호출자 트랜잭션 종료까지 유지된다.
 * 잠금 순서는 Order → Payment → Inventory이다. 모든 결제 생성 및 승인 시작 경로는 같은 트랜잭션에서 이 API를 먼저 호출해야 한다.
 */
public interface GetPayableOrderApi {
    GetPayableOrderRes execute(@NotNull @Valid GetPayableOrderReq request);
}
