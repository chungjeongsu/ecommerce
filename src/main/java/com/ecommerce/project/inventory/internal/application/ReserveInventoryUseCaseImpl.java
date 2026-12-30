package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.ReserveInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ReserveInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.ReserveInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ReserveInventoryUseCaseImpl implements ReserveInventoryUseCase {
    private final InventoryRepository inventoryRepository;
    private final LockProductVariantsApi lockProductVariantsApi;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReserveInventoryResult execute(final ReserveInventoryCommand command) {
        ensureValidCommand(command);
        ensureUniqueVariants(command.items());
        ensureVariantsAreOrderable(command.items());

        List<Inventory> inventories = lockInventories(command.items());
        Map<Long, Inventory> inventoriesByVariantId = indexInventories(inventories);
        ensureInventoriesCanBeReserved(command, inventoriesByVariantId);

        List<ReserveInventoryResult.Shortage> shortages = findShortages(command, inventoriesByVariantId);
        if (!shortages.isEmpty()) {
            return new ReserveInventoryResult(false, shortages);
        }

        reserveItems(command, inventoriesByVariantId);
        inventoryRepository.saveAllAndFlush(inventories);

        return new ReserveInventoryResult(true, List.of());
    }

    private void ensureValidCommand(final ReserveInventoryCommand command) {
        if (command == null || command.orderId() == null || command.orderId() <= 0
                || command.items() == null || command.items().isEmpty()) {
            throw new IllegalArgumentException("재고 예약 요청에는 주문 ID와 주문 항목이 필요합니다.");
        }
        if (command.items().stream().anyMatch(item -> item == null
                || item.orderItemId() == null || item.orderItemId() <= 0
                || item.variantId() == null || item.variantId() <= 0
                || item.quantity() <= 0)) {
            throw new IllegalArgumentException("주문 항목 ID, Variant ID와 예약 수량은 양수여야 합니다.");
        }
    }

    private void ensureUniqueVariants(final List<ReserveInventoryCommand.OrderItem> items) {
        Set<Long> variantIds = new HashSet<>();
        for (ReserveInventoryCommand.OrderItem item : items) {
            if (!variantIds.add(item.variantId())) {
                throw new BusinessException(InventoryErrorCode.DUPLICATE_INVENTORY_RESERVATION);
            }
        }
    }

    private void ensureVariantsAreOrderable(final List<ReserveInventoryCommand.OrderItem> items) {
        var variants = lockProductVariantsApi.execute(new LockProductVariantsReq(
                items.stream().map(ReserveInventoryCommand.OrderItem::variantId).toList())).variants();
        if (variants.stream().anyMatch(v -> v.productDeleted() || v.variantDeleted())) {
            throw new BusinessException(InventoryErrorCode.VARIANT_NOT_ACTIVE);
        }
    }

    private List<Inventory> lockInventories(final List<ReserveInventoryCommand.OrderItem> items) {
        List<Long> variantIds = items.stream().map(ReserveInventoryCommand.OrderItem::variantId).toList();
        List<Inventory> inventories = inventoryRepository.findAllByVariantIdInForUpdateOrderById(variantIds);
        if (inventories.size() != variantIds.size()) {
            throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_FOUND);
        }
        return inventories;
    }

    private Map<Long, Inventory> indexInventories(final List<Inventory> inventories) {
        Map<Long, Inventory> inventoriesByVariantId = new HashMap<>();
        inventories.forEach(inventory -> inventoriesByVariantId.put(inventory.getVariantId(), inventory));
        return inventoriesByVariantId;
    }

    private void ensureInventoriesCanBeReserved(
            final ReserveInventoryCommand command,
            final Map<Long, Inventory> inventoriesByVariantId
    ) {
        for (ReserveInventoryCommand.OrderItem item : command.items()) {
            Inventory inventory = inventoriesByVariantId.get(item.variantId());
            if (inventory.getStatus() != InventoryStatus.ACTIVE) {
                throw new BusinessException(InventoryErrorCode.INVENTORY_NOT_ACTIVE);
            }
            if (inventory.hasReservationForOrder(command.orderId())) {
                throw new BusinessException(InventoryErrorCode.DUPLICATE_INVENTORY_RESERVATION);
            }
        }
    }

    private List<ReserveInventoryResult.Shortage> findShortages(
            final ReserveInventoryCommand command,
            final Map<Long, Inventory> inventoriesByVariantId
    ) {
        return command.items().stream()
                .filter(item -> item.quantity() > inventoriesByVariantId.get(item.variantId()).getAvailableQuantity())
                .map(item -> new ReserveInventoryResult.Shortage(
                        item.variantId(),
                        item.quantity(),
                        inventoriesByVariantId.get(item.variantId()).getAvailableQuantity()))
                .toList();
    }

    private void reserveItems(
            final ReserveInventoryCommand command,
            final Map<Long, Inventory> inventoriesByVariantId
    ) {
        command.items().forEach(item -> inventoriesByVariantId.get(item.variantId())
                .reserve(command.orderId(), item.orderItemId(), item.quantity()));
    }
}
