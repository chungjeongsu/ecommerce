package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.PrepareOrderPaymentResultRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 결제 결과 반영 전 주문을 조회한다. 호출자 트랜잭션이 필수이며(MANDATORY),
 * Order를 Payment와 Inventory보다 먼저 잠그고 호출자 트랜잭션 종료까지 잠금을 유지한다.
 * 주문 상태와 기한에 관계없이 조회하며 데이터를 변경하지 않는다.
 */
public interface PrepareOrderPaymentResultApi {
    PrepareOrderPaymentResultRes execute(@NotNull @Valid PrepareOrderPaymentResultReq request);
}
