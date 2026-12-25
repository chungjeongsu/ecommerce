package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq.Outcome;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.PrepareOrderPaymentResultRes;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import jakarta.validation.Validation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;

class ApplyOrderPaymentResultApiImplTest {
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026, 1, 1, 0, 0);
    private final PrepareOrderPaymentResultApi prepare = mock(PrepareOrderPaymentResultApi.class);
    private final OrderRepository repository = mock(OrderRepository.class);
    private final ApplyOrderPaymentResultApiImpl api = new ApplyOrderPaymentResultApiImpl(prepare, repository);
    private final Order order = Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(2L, "상품", null, 1250, 2)), DEADLINE.minusHours(1), DEADLINE);

    private void setup(PrepareOrderPaymentResultRes.Status status) {
        when(prepare.execute(any())).thenReturn(new PrepareOrderPaymentResultRes(42L, 2500, status));
        when(repository.findById(42L)).thenReturn(Optional.of(order));
    }
    private ApplyOrderPaymentResultReq request(Outcome outcome, long amount, LocalDateTime time) {
        return new ApplyOrderPaymentResultReq(42L, outcome, amount, time);
    }
    private void terminate(Outcome outcome) {
        switch (outcome) {
            case PAID -> order.pay();
            case CANCELLED -> order.cancel();
            case EXPIRED -> order.expire(DEADLINE);
        }
    }
    private void preparedFirst() {
        var sequence = inOrder(prepare, repository);
        sequence.verify(prepare).execute(new PrepareOrderPaymentResultReq(42L));
        sequence.verify(repository).findById(42L);
    }
    @ParameterizedTest
    @EnumSource(Outcome.class)
    @DisplayName("준비 주문에 확정 결과를 반영한다")
    void applies(Outcome outcome) {
        // given
        setup(PrepareOrderPaymentResultRes.Status.READY);
        // when
        var result = api.execute(request(outcome, 2500, DEADLINE.plusHours(1)));
        // then
        assertThat(result.orderId()).isEqualTo(42L);
        assertThat(result.changed()).isTrue();
        assertThat(result.status().name()).isEqualTo(outcome.name());
        assertThat(order.getStatus().name()).isEqualTo(outcome.name());
        preparedFirst();
    }
    @ParameterizedTest
    @MethodSource("expirationTimes")
    @DisplayName("만료 확정은 기한 정각과 이후에 반영된다")
    void expirationAtOrAfterDeadline(LocalDateTime time) {
        // given
        setup(PrepareOrderPaymentResultRes.Status.READY);
        // when
        var result = api.execute(request(Outcome.EXPIRED, 2500, time));
        // then
        assertThat(result.changed()).isTrue();
        assertThat(order.getStatus().name()).isEqualTo("EXPIRED");
        preparedFirst();
    }
    static Stream<LocalDateTime> expirationTimes() { return Stream.of(DEADLINE, DEADLINE.plusNanos(1)); }
    @Test @DisplayName("기한 전 만료 결과는 거절하고 상태를 유지한다")
    void rejectsEarlyExpiration() {
        // given
        setup(PrepareOrderPaymentResultRes.Status.READY);
        // when & then
        assertThatThrownBy(() -> api.execute(request(Outcome.EXPIRED, 2500, DEADLINE.minusNanos(1))))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(OrderErrorCode.PAYMENT_RESULT_CONFLICT));
        assertThat(order.getStatus().name()).isEqualTo("READY");
        preparedFirst();
    }
    @ParameterizedTest
    @EnumSource(value = PrepareOrderPaymentResultRes.Status.class, names = {"READY", "PAID"})
    @DisplayName("결제 금액 불일치는 중복 판단보다 먼저 거절한다")
    void rejectsIncorrectAmount(PrepareOrderPaymentResultRes.Status status) {
        // given
        if (status == PrepareOrderPaymentResultRes.Status.PAID) order.pay();
        setup(status);
        // when & then
        assertThatThrownBy(() -> api.execute(request(Outcome.PAID, 2499, DEADLINE)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(OrderErrorCode.PAYMENT_AMOUNT_MISMATCH));
        assertThat(order.getStatus().name()).isEqualTo(status.name());
        verify(prepare).execute(new PrepareOrderPaymentResultReq(42L));
        verifyNoInteractions(repository);
    }
    @ParameterizedTest @EnumSource(Outcome.class)
    @DisplayName("같은 최종 결과는 변경 없이 반환한다")
    void duplicate(Outcome outcome) {
        // given
        terminate(outcome);
        setup(PrepareOrderPaymentResultRes.Status.valueOf(outcome.name()));
        // when
        var result = api.execute(request(outcome, 2500, DEADLINE));
        // then
        assertThat(result.changed()).isFalse();
        assertThat(result.status().name()).isEqualTo(outcome.name());
        assertThat(order.getStatus().name()).isEqualTo(outcome.name());
        verify(prepare).execute(new PrepareOrderPaymentResultReq(42L));
        verifyNoInteractions(repository);
    }
    static Stream<Arguments> conflicts() {
        return Stream.of(Outcome.values()).flatMap(current -> Stream.of(Outcome.values()).filter(next -> next != current).map(next -> Arguments.of(current, next)));
    }
    @ParameterizedTest @MethodSource("conflicts")
    @DisplayName("서로 다른 최종 결과는 충돌로 거절한다")
    void conflicts(Outcome current, Outcome next) {
        // given
        terminate(current);
        setup(PrepareOrderPaymentResultRes.Status.valueOf(current.name()));
        // when & then
        assertThatThrownBy(() -> api.execute(request(next, 2500, DEADLINE)))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(OrderErrorCode.PAYMENT_RESULT_CONFLICT);
                    assertThat(e.getErrorCode().getStatus().value()).isEqualTo(409);
                });
        assertThat(order.getStatus().name()).isEqualTo(current.name());
        verify(prepare).execute(new PrepareOrderPaymentResultReq(42L));
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("준비 단계의 주문 미존재 오류를 그대로 전달한다")
    void propagatesPrepareFailure() {
        // given
        var failure = new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        when(prepare.execute(any())).thenThrow(failure);
        // when & then
        assertThatThrownBy(() -> api.execute(request(Outcome.PAID, 2500, DEADLINE))).isSameAs(failure);
        verify(prepare).execute(new PrepareOrderPaymentResultReq(42L));
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("요청의 식별자 금액 결과와 시각을 실제 Validator로 검증한다")
    void validatesRequest() {
        // given
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            // when & then
            assertThat(validator.validate(request(Outcome.PAID, 0, DEADLINE))).isEmpty();
            assertThat(validator.validate(new ApplyOrderPaymentResultReq(0L, Outcome.PAID, 0, DEADLINE))).extracting(v -> v.getPropertyPath().toString()).containsExactly("orderId");
            assertThat(validator.validate(new ApplyOrderPaymentResultReq(-1L, Outcome.PAID, 0, DEADLINE))).hasSize(1);
            assertThat(validator.validate(new ApplyOrderPaymentResultReq(null, Outcome.PAID, 0, DEADLINE))).hasSize(1);
            assertThat(validator.validate(request(Outcome.PAID, -1, DEADLINE))).extracting(v -> v.getPropertyPath().toString()).containsExactly("amount");
            assertThat(validator.validate(request(null, 0, DEADLINE))).extracting(v -> v.getPropertyPath().toString()).containsExactly("outcome");
            assertThat(validator.validate(request(Outcome.PAID, 0, null))).extracting(v -> v.getPropertyPath().toString()).containsExactly("confirmedAt");
        }
    }
}
