package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.ApplyOrderPaymentResultRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 검증된 PG 확정 결과만 반영한다. 호출자 트랜잭션이 필수이다(MANDATORY).
 * 호출자는 같은 트랜잭션에서 PrepareOrderPaymentResultApi로 주문을 먼저 잠근 다음
 * Payment 변경, 이 API, Inventory 처리 순서로 조정한다. changed=false이면 Inventory 처리를 반복하지 않는다.
 */
public interface ApplyOrderPaymentResultApi {
    ApplyOrderPaymentResultRes execute(@NotNull @Valid ApplyOrderPaymentResultReq request);
}
