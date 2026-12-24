package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.response.ConfirmInventoryReservationRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** 결제 모듈이 결제의 최종 성공을 확인한 트랜잭션에서 호출한다. */
public interface ConfirmInventoryReservationApi {
    ConfirmInventoryReservationRes execute(@NotNull @Valid ConfirmInventoryReservationReq request);
}
