package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * 주문 상태·기한·금액·항목을 조회하고 주문 루트를 잠근다. ACCEPTED만으로 결제·예약 상태를 보장하지 않는다.
 * 같은 트랜잭션에서 변경할 경우 주문 잠금은 트랜잭션 종료까지 유지된다.
 * 존재하지 않는 주문은 주문 없음 오류를 반환한다.
 */
public interface GetPaymentOrderApi {
    GetPaymentOrderRes execute(@NotNull @Valid GetPaymentOrderReq request);
}
