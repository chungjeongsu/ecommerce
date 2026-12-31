package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.config.OrderProperties;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@RequiredArgsConstructor
public class CreateOrderUseCaseImpl implements CreateOrderUseCase {

    private final Validator validator;
    private final OrderRepository orderRepository;
    private final AuthorizeBuyerApi authorizeBuyerApi;
    private final LockProductVariantsApi lockProductVariantsApi;
    private final ReserveInventoryApi reserveInventoryApi;
    private final Clock clock;
    private final OrderProperties properties;

    @Override
    @Transactional
    public CreateOrderResult execute(final CreateOrderCommand command) {
        validate(command);
        authorizeBuyer(command.buyerId());
        // 모든 Product 잠금과 가격 검증을 저장·예약보다 먼저 완료한다.
        Map<Long, VariantInfo> variants = lockAndValidatePrices(command);
        List<OrderItem> items = createItems(command, variants);
        return saveAndReserve(command, items);
    }

    private void validate(final CreateOrderCommand command) {
        if (command == null || !validator.validate(command).isEmpty()) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
        Set<Long> variantIds = new HashSet<>();
        for (var item : command.items()) {
            if (!variantIds.add(item.variantId())) {
                throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
            }
        }
    }

    private void authorizeBuyer(final Long buyerId) {
        var authorization = authorizeBuyerApi.execute(new AuthorizeBuyerReq(buyerId));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED);
        }
    }

    private Map<Long, VariantInfo> lockAndValidatePrices(final CreateOrderCommand command) {
        List<Long> variantIds = command.items().stream()
                .map(CreateOrderCommand.Item::variantId)
                .toList();
        var response = lockProductVariantsApi.execute(new LockProductVariantsReq(variantIds));
        Map<Long, VariantInfo> variants = response.variants().stream()
                .collect(Collectors.toMap(VariantInfo::variantId, variant -> variant));
        for (var item : command.items()) {
            VariantInfo variant = variants.get(item.variantId());
            if (variant == null || variant.productDeleted() || variant.variantDeleted()) {
                throw new BusinessException(OrderErrorCode.ITEM_NOT_ORDERABLE);
            }
            if (item.expectedUnitPrice().longValue() != variant.unitPrice()) {
                throw new BusinessException(OrderErrorCode.PRICE_CHANGED);
            }
        }
        return variants;
    }

    private List<OrderItem> createItems(final CreateOrderCommand command,
            final Map<Long, VariantInfo> variants) {
        return command.items().stream()
                .map(item -> toOrderItem(item, variants.get(item.variantId())))
                .toList();
    }

    private OrderItem toOrderItem(final CreateOrderCommand.Item item, final VariantInfo variant) {
        String optionCombination = variant.options().stream()
                .map(option -> option.optionName() + ": " + option.optionValue())
                .collect(Collectors.joining(", "));
        return OrderItem.of(variant.variantId(), variant.productName(), optionCombination,
                variant.unitPrice(), item.quantity());
    }

    private CreateOrderResult saveAndReserve(final CreateOrderCommand command, final List<OrderItem> items) {
        Order order = createOrder(command, items);
        Order savedOrder = orderRepository.saveAndFlush(order);
        ReserveInventoryRes reservation = reserveInventory(savedOrder);
        if (!reservation.reserved()) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return toFailure(savedOrder, reservation);
        }
        return new CreateOrderSuccessResult(savedOrder.getId(), savedOrder.getOrderCode());
    }

    private Order createOrder(final CreateOrderCommand command, final List<OrderItem> items) {
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            return Order.of(UUID.randomUUID(), command.buyerId(), items, now, now.plus(properties.expirationDuration()));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
    }

    private ReserveInventoryRes reserveInventory(final Order order) {
        var items = order.getItems().stream()
                .map(item -> new ReserveInventoryReq.OrderItem(item.getId(), item.getVariantId(), item.getQuantity())).toList();
        return reserveInventoryApi.execute(new ReserveInventoryReq(order.getId(), items));
    }

    private CreateOrderFailureResult toFailure(final Order order,
            final ReserveInventoryRes reservation) {
        Map<Long, OrderItem> itemsByVariant = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getVariantId, item -> item));
        var shortages = reservation.shortages().stream().map(shortage -> {
            OrderItem item = itemsByVariant.get(shortage.variantId());
            String displayName = toDisplayName(item);
            return new CreateOrderFailureResult.Shortage(shortage.variantId(), displayName,
                    shortage.requestedQuantity(), shortage.availableQuantity());
        }).toList();
        return new CreateOrderFailureResult(shortages);
    }

    private String toDisplayName(final OrderItem item) {
        if (item.getOptionCombination().isEmpty()) {
            return item.getProductName();
        }
        return item.getProductName() + " " + item.getOptionCombination();
    }
}
