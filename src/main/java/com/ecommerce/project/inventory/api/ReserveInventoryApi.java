package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * 상품 존재·삭제 검증과 Product 루트 잠금은 Inventory 잠금 전에 배치로 수행한다.
 * 상위 주문 트랜잭션에 참여하며 모든 항목을 성공시키거나 예약을 생성하지 않는다.
 */
public interface ReserveInventoryApi {
    ReserveInventoryRes execute(@NotNull @Valid ReserveInventoryReq request);
}
