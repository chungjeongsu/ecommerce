package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.api.response.StartClosingInventoryRes;

/**
 * 삭제 호출자가 Product 루트 잠금과 권한 검증을 마친 뒤 호출한다.
 * 모든 대상 Inventory 루트를 먼저 잠그며 없음·CLOSING·CLOSED는 정상 처리한다.
 * 실패는 호출자 트랜잭션으로 전파된다.
 */
public interface StartClosingInventoryApi {
    StartClosingInventoryRes execute(StartClosingInventoryReq request);
}
