package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.CancelOrderByPaymentReq;
import com.ecommerce.project.order.api.response.CancelOrderByPaymentRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * PG 최종 실패 후 ACCEPTED 주문을 CANCELLED로 변경한다.
 * 잘못된 입력, 존재하지 않는 주문 또는 ACCEPTED가 아닌 상태는 오류로 거부한다.
 * 호출자는 모든 예약 해제를 같은 트랜잭션에서 처리하며 실패 시 주문 변경도 롤백한다.
 */
public interface CancelOrderByPaymentApi {
    CancelOrderByPaymentRes execute(@NotNull @Valid CancelOrderByPaymentReq request);
}
