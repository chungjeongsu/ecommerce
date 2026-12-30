package com.ecommerce.project.inventory.api.request;
import java.util.List;
public record GetOrderReservationStatusReq(Long orderId, List<Item> items) {
    public GetOrderReservationStatusReq {
        if (orderId == null || orderId <= 0 || items == null || items.isEmpty()) {
            throw new IllegalArgumentException("주문과 기대 예약 항목은 필수입니다.");
        }
        items = List.copyOf(items);
        if (items.stream().anyMatch(i -> i.orderItemId() == null || i.orderItemId() <= 0
                || i.variantId() == null || i.variantId() <= 0 || i.quantity() <= 0)
                || items.stream().map(Item::orderItemId).distinct().count() != items.size()
                || items.stream().map(Item::variantId).distinct().count() != items.size()) {
            throw new IllegalArgumentException("유효한 고유 주문 항목이 필요합니다.");
        }
    }
    public record Item(Long orderItemId, Long variantId, int quantity) {}
}
