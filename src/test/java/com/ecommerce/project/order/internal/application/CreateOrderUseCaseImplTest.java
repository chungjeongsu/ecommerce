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
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CreateOrderUseCaseImplTest {
    private final jakarta.validation.Validator validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {0, 100})
    @DisplayName("전 항목 가격이 일치하면 0원도 서버 스냅샷으로 저장하고 전체 예약에 성공한다")
    void savesServerSnapshotsAndReservesAllItems(long price) {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        when(products.execute(any())).thenReturn(new com.ecommerce.project.product.api.response.LockProductVariantsRes(List.of(
                new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(1L, 1L, 1L, false, false, (int) price, "서버상품", List.of(new com.ecommerce.project.product.api.response.LockProductVariantsRes.OptionSelection("색상", "빨강"))),
                new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(2L, 2L, 1L, false, false, (int) price, "둘째상품", List.of()))));
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            var saved = invocation.getArgument(0, com.ecommerce.project.order.internal.domain.Order.class);
            org.springframework.test.util.ReflectionTestUtils.setField(saved, "id", 10L);
            for (int i = 0; i < saved.getItems().size(); i++) {
                org.springframework.test.util.ReflectionTestUtils.setField(saved.getItems().get(i), "id", 20L + i);
            }
            return saved;
        });
        when(inventory.execute(any())).thenReturn(new com.ecommerce.project.inventory.api.response.ReserveInventoryRes(true, List.of()));
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when
        var result = useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(1L, 2, price), new CreateOrderCommand.Item(2L, 3, price))));
        // then
        org.assertj.core.api.Assertions.assertThat(result).isInstanceOfSatisfying(com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult.class,
                success -> org.assertj.core.api.Assertions.assertThat(success.orderId()).isEqualTo(10L));
        var saved = org.mockito.ArgumentCaptor.forClass(com.ecommerce.project.order.internal.domain.Order.class);
        var sequence = org.mockito.Mockito.inOrder(products, repository, inventory);
        sequence.verify(products).execute(any());
        sequence.verify(repository).saveAndFlush(saved.capture());
        sequence.verify(inventory).execute(new com.ecommerce.project.inventory.api.request.ReserveInventoryReq(10L, List.of(
                new com.ecommerce.project.inventory.api.request.ReserveInventoryReq.OrderItem(20L, 1L, 2),
                new com.ecommerce.project.inventory.api.request.ReserveInventoryReq.OrderItem(21L, 2L, 3))));
        org.assertj.core.api.Assertions.assertThat(saved.getValue().getItems()).extracting("productName", "optionCombination", "unitPrice", "quantity")
                .containsExactly(org.assertj.core.api.Assertions.tuple("서버상품", "색상: 빨강", price, 2), org.assertj.core.api.Assertions.tuple("둘째상품", "", price, 3));
        org.assertj.core.api.Assertions.assertThat(saved.getValue().getTotalAmount()).isEqualTo(price * 5);
    }

    @Test
    @DisplayName("두 번째 가격만 달라도 저장과 예약을 하지 않고 재시도에서 첫 항목도 다시 검사한다")
    void validatesEveryPriceOnEveryAttempt() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        var first = new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(1L, 1L, 1L, false, false, 100, "첫상품", List.of());
        var second = new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(2L, 2L, 1L, false, false, 200, "둘상품", List.of());
        var changedFirst = new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(1L, 1L, 1L, false, false, 300, "첫상품", List.of());
        when(products.execute(any())).thenReturn(
                new com.ecommerce.project.product.api.response.LockProductVariantsRes(List.of(first, second)),
                new com.ecommerce.project.product.api.response.LockProductVariantsRes(List.of(changedFirst, second)));
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(1L, 1, 100L), new CreateOrderCommand.Item(2L, 1, 100L)))))
                .isInstanceOfSatisfying(BusinessException.class, e -> org.junit.jupiter.api.Assertions.assertEquals(com.ecommerce.project.order.internal.exception.OrderErrorCode.PRICE_CHANGED, e.getErrorCode()));
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(1L, 1, 100L), new CreateOrderCommand.Item(2L, 1, 200L)))))
                .isInstanceOf(BusinessException.class);
        org.mockito.Mockito.verify(products, org.mockito.Mockito.times(2)).execute(any());
        verifyNoInteractions(repository, inventory);
    }

    @Test
    @DisplayName("Command의 고객 확인 단가는 필수이며 음수를 거부한다")
    void validatesCommandPrices() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        for (Long price : new Long[]{null, -1L}) {
            assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(1L, 1, price)))))
                    .isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(repository, users, products, inventory);
    }

    @Test
    @DisplayName("고정 시계와 설정된 유효 시간으로 주문 생성 및 만료 시각을 정한다")
    void createsOrderUsingFixedClockAndDuration() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        var clock = Clock.fixed(java.time.Instant.parse("2026-01-02T03:04:05Z"), java.time.ZoneOffset.UTC);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        when(products.execute(any())).thenReturn(new com.ecommerce.project.product.api.response.LockProductVariantsRes(List.of(new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(2L, 1L, 1L, false, false, 100, "상품", List.of()))));
        var stop = new IllegalStateException("저장 확인");
        when(repository.saveAndFlush(any())).thenThrow(stop);
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, clock, new OrderProperties(Duration.ofMinutes(45)));
        // when
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1, 100L))))).isSameAs(stop);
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
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        var command = new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1, 100L), new CreateOrderCommand.Item(2L, 2, 100L)));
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
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(false));
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1, 100L)))))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository, products, inventory);
    }

    @Test
    @DisplayName("상품 조회 실패는 전파되고 주문 저장과 재고 예약은 수행하지 않는다")
    void propagatesProductFailure() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var products = mock(LockProductVariantsApi.class);
        var inventory = mock(ReserveInventoryApi.class);
        when(users.execute(any())).thenReturn(new com.ecommerce.project.user.api.response.AuthorizeBuyerRes(true));
        var failure = new IllegalStateException("상품 조회 실패");
        when(products.execute(any())).thenThrow(failure);
        var useCase = new CreateOrderUseCaseImpl(validator, repository, users, products, inventory, Clock.systemUTC(), new OrderProperties(Duration.ofMinutes(30)));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreateOrderCommand(1L, List.of(new CreateOrderCommand.Item(2L, 1, 100L)))))
                .isSameAs(failure);
        verifyNoInteractions(repository, inventory);
    }
}
