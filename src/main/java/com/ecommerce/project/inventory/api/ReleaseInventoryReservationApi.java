package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.inventory.api.response.ReleaseInventoryReservationRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 주문 취소·만료 또는 결제 최종 실패가 확인된 후 호출한다. 결제가 IN_PROGRESS 또는 UNKNOWN이면 호출하지 않는다. */
public interface ReleaseInventoryReservationApi {
    ReleaseInventoryReservationRes execute(@NotNull @Valid ReleaseInventoryReservationReq request);
}
