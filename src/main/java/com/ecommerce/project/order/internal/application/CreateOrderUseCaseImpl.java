package com.ecommerce.project.order.internal.application;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import jakarta.validation.Validator;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.*;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.config.OrderProperties;
import com.ecommerce.project.order.internal.domain.*;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
@Service @RequiredArgsConstructor
public class CreateOrderUseCaseImpl implements CreateOrderUseCase {
    private final Validator validator;
    private final OrderRepository repository;
    private final AuthorizeBuyerApi users;
    private final LockProductVariantsApi products;
    private final ReserveInventoryApi inventory;
    private final Clock clock;
    private final OrderProperties properties;
    @Override
    @Transactional
    public CreateOrderResult execute(final CreateOrderCommand command) {
        validate(command);
        authorizeBuyer(command.buyerId());
        // 모든 Product 잠금과 가격 검증을 저장·예약보다 먼저 완료한다.
        var variants = lockAndValidatePrices(command);
        List<OrderItem> items = createItems(command, variants);
        return saveAndReserve(command, items);
    }

    private void validate(CreateOrderCommand command) {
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

    private void authorizeBuyer(Long buyerId) {
        var authorization = users.execute(new AuthorizeBuyerReq(buyerId));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED);
        }
    }

    private Map<Long, VariantInfo> lockAndValidatePrices(CreateOrderCommand command) {
        var response = products.execute(new LockProductVariantsReq(command.items().stream().map(CreateOrderCommand.Item::variantId).toList()));
        var variants = response.variants().stream().collect(Collectors.toMap(v -> v.variantId(), v -> v));
        for (var item : command.items()) {
            var variant = variants.get(item.variantId());
            if (variant == null || variant.productDeleted() || variant.variantDeleted()) {
                throw new BusinessException(OrderErrorCode.ITEM_NOT_ORDERABLE);
            }
            if (item.expectedUnitPrice().longValue() != variant.unitPrice()) {
                throw new BusinessException(OrderErrorCode.PRICE_CHANGED);
            }
        }
        return variants;
    }

    private List<OrderItem> createItems(CreateOrderCommand command,
            Map<Long, VariantInfo> variants) {
        return command.items().stream().map(item -> {
            var variant = variants.get(item.variantId());
            String options = variant.options().stream().map(o -> o.optionName() + ": " + o.optionValue()).collect(Collectors.joining(", "));
            return OrderItem.of(variant.variantId(), variant.productName(), options, variant.unitPrice(), item.quantity());
        }).toList();
    }

    private CreateOrderResult saveAndReserve(CreateOrderCommand command, List<OrderItem> items) {
        Order order = createOrder(command, items);
        Order savedOrder = repository.saveAndFlush(order);
        var reservation = reserveInventory(savedOrder);
        if (!reservation.reserved()) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return toFailure(savedOrder, reservation);
        }
        return new CreateOrderSuccessResult(savedOrder.getId(), savedOrder.getOrderCode());
    }

    private Order createOrder(CreateOrderCommand command, List<OrderItem> items) {
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            return Order.of(UUID.randomUUID(), command.buyerId(), items, now, now.plus(properties.expirationDuration()));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
    }

    private ReserveInventoryRes reserveInventory(Order order) {
        var items = order.getItems().stream()
                .map(i -> new ReserveInventoryReq.OrderItem(i.getId(), i.getVariantId(), i.getQuantity())).toList();
        return inventory.execute(new ReserveInventoryReq(order.getId(), items));
    }

    private CreateOrderFailureResult toFailure(Order order,
            ReserveInventoryRes reservation) {
        Map<Long, OrderItem> byVariant = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getVariantId, i -> i));
        var shortages = reservation.shortages().stream().map(shortage -> {
            var item = byVariant.get(shortage.variantId());
            String name = item.getProductName() + (item.getOptionCombination().isEmpty() ? "" : " " + item.getOptionCombination());
            return new CreateOrderFailureResult.Shortage(shortage.variantId(), name,
                    shortage.requestedQuantity(), shortage.availableQuantity());
        }).toList();
        return new CreateOrderFailureResult(shortages);
    }


}
