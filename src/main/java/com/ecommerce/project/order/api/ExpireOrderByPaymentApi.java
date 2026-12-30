package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.ExpireOrderByPaymentReq;
import com.ecommerce.project.order.api.response.ExpireOrderByPaymentRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * ACCEPTED 주문의 만료 기한이 요청한 현재 시각 이하일 때 EXPIRED로 변경한다.
 * 잘못된 입력이나 시각 누락, 존재하지 않는 주문, 상태 충돌 또는 기한 미도래는 오류로 거부한다.
 * 호출자는 필요시 PG 결과를 먼저 확인하고 모든 예약 해제를 같은 트랜잭션에서 처리하며 실패 시 롤백한다.
 */
public interface ExpireOrderByPaymentApi {
    ExpireOrderByPaymentRes execute(@NotNull @Valid ExpireOrderByPaymentReq request);
}
