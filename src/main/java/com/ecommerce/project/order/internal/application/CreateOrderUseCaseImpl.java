package com.ecommerce.project.order.internal.application;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.*;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.config.OrderProperties;
import com.ecommerce.project.order.internal.domain.*;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.product.api.GetOrderableVariantApi;
import com.ecommerce.project.product.api.request.GetOrderableVariantReq;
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
    private final OrderRepository repository; private final AuthorizeBuyerApi users; private final GetOrderableVariantApi products;
    private final ReserveInventoryApi inventory; private final Clock clock; private final OrderProperties properties;
    @Override @Transactional public CreateOrderResult execute(CreateOrderCommand command) {
        validate(command);
        var authorization = users.execute(new AuthorizeBuyerReq(command.buyerId()));
        if (authorization == null || !authorization.authorized()) throw new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED);
        List<OrderItem> items = new ArrayList<>();
        for (var item : command.items()) {
            var variant = products.execute(new GetOrderableVariantReq(item.variantId()));
            String options = variant.options().stream().map(o -> o.optionName() + ": " + o.valueName()).collect(Collectors.joining(", "));
            try { items.add(OrderItem.of(variant.variantId(), variant.productName(), options, variant.unitPrice(), item.quantity())); }
            catch (IllegalArgumentException e) { throw new BusinessException(OrderErrorCode.INVALID_REQUEST); }
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Order order;
        try { order = Order.of(UUID.randomUUID(), command.buyerId(), items, now, now.plus(properties.expirationDuration())); }
        catch (IllegalArgumentException e) { throw new BusinessException(OrderErrorCode.INVALID_REQUEST); }
        order = repository.saveAndFlush(order);
        var requestItems = order.getItems().stream().map(i -> new ReserveInventoryReq.OrderItem(i.getId(), i.getVariantId(), i.getQuantity())).toList();
        var reservation = inventory.execute(new ReserveInventoryReq(order.getId(), requestItems));
        if (!reservation.reserved()) {
            Map<Long, OrderItem> byVariant = order.getItems().stream().collect(Collectors.toMap(OrderItem::getVariantId, i -> i));
            var shortages = reservation.shortages().stream().map(s -> { var i = byVariant.get(s.variantId()); String name = i.getProductName() + (i.getOptionCombination().isEmpty() ? "" : " " + i.getOptionCombination()); return new CreateOrderFailureResult.Shortage(s.variantId(), name, s.requestedQuantity(), s.availableQuantity()); }).toList();
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return new CreateOrderFailureResult(shortages);
        }
        return new CreateOrderSuccessResult(order.getId(), order.getOrderCode());
    }
    private void validate(CreateOrderCommand c) {
        if (c == null || c.buyerId() == null || c.buyerId() <= 0 || c.items() == null || c.items().isEmpty()) throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        Set<Long> ids = new HashSet<>();
        for (var i : c.items()) if (i == null || i.variantId() == null || i.variantId() <= 0 || i.quantity() < 1 || i.quantity() > 100 || !ids.add(i.variantId())) throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
    }
}
