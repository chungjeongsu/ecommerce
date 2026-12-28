package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.config.OrderProperties;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.product.api.GetOrderableVariantApi;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CreateOrderUseCaseImplTest {
    @Test
    @DisplayName("고정 시계와 설정된 유효 시간으로 주문 생성 및 만료 시각을 정한다")
    void createsOrderUsingFixedClockAndDuration() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(GetOrderableVariantApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        var clock = Clock.fixed(java.time.Instant.parse("2026-01-02T03:04:05Z"), java.time.ZoneOffset.UTC);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        when(products.execute(any())).thenReturn(new com.ecommerce.project.product.api.response.GetOrderableVariantRes(1L, 2L, "상품", 100, List.of()));
        var stop = new IllegalStateException("저장 확인");
        when(repository.saveAndFlush(any())).thenThrow(stop);
        var useCase = new CreateOrderUseCaseImpl(repository, users, products, inventory, clock, new OrderProperties(Duration.ofMinutes(45)));
        // when
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1))))).isSameAs(stop);
        // then
        var order = org.mockito.ArgumentCaptor.forClass(com.ecommerce.project.order.internal.domain.Order.class);
        org.mockito.Mockito.verify(repository).saveAndFlush(order.capture());
        org.assertj.core.api.Assertions.assertThat(order.getValue().getCreatedAt()).isEqualTo(java.time.LocalDateTime.of(2026, 1, 2, 3, 4, 5));
        org.assertj.core.api.Assertions.assertThat(order.getValue().getExpiresAt()).isEqualTo(java.time.LocalDateTime.of(2026, 1, 2, 3, 49, 5));
    }
    @Test
    @DisplayName("중복 상품 옵션을 포함한 주문은 외부 호출 전에 거부한다")
    void rejectsDuplicateVariant() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(GetOrderableVariantApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        var useCase = new CreateOrderUseCaseImpl(repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        var command = new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1), new CreateOrderCommand.Item(2L, 2)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(command)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository, users, products, inventory);
    }

    @Test
    @DisplayName("주문 유효 시간은 양수여야 한다")
    void rejectsNonpositiveDuration() {
        // when & then
        assertThatThrownBy(() -> new OrderProperties(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test
    @DisplayName("구매자 권한이 거부되면 상품 조회와 주문 저장을 수행하지 않는다")
    void rejectsUnauthorizedBuyer() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(GetOrderableVariantApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(false));
        var useCase = new CreateOrderUseCaseImpl(repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1)))))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository, products, inventory);
    }

    @Test
    @DisplayName("상품 조회 실패는 전파되고 주문 저장과 재고 예약은 수행하지 않는다")
    void propagatesProductFailure() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(GetOrderableVariantApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        var failure = new IllegalStateException("상품 조회 실패");
        when(products.execute(any())).thenThrow(failure);
        var useCase = new CreateOrderUseCaseImpl(repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1)))))
                .isSameAs(failure);
        verifyNoInteractions(repository, inventory);
    }
}
