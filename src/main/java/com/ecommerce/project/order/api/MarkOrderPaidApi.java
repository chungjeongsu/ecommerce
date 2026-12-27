package com.ecommerce.project.order.api;

import com.ecommerce.project.order.api.request.MarkOrderPaidReq;
import com.ecommerce.project.order.api.response.MarkOrderPaidRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * PG 최종 성공 후 호출한다. READY만 변경하며 호출자의 트랜잭션에 참여한다.
 * 주문이 존재하지 않거나 현재 상태에서 변경할 수 없으면 오류를 반환한다.
 */
public interface MarkOrderPaidApi {
    MarkOrderPaidRes execute(@NotNull @Valid MarkOrderPaidReq request);
}
