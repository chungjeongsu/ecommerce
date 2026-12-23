package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.internal.application.command.ReserveInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ReserveInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.ReserveInventoryUseCase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReserveInventoryApiImplTest {
    @Mock ReserveInventoryUseCase reserveInventoryUseCase;
    @InjectMocks ReserveInventoryApiImpl api;

    @Test
    @DisplayName("공개 요청을 내부 Command로 바꾸고 성공 결과를 반환한다")
    void maps_request_and_success_result() {
        // given
        ReserveInventoryReq request = new ReserveInventoryReq(100L, List.of(
                new ReserveInventoryReq.OrderItem(101L, 10L, 2)));
        ReserveInventoryCommand command = new ReserveInventoryCommand(100L, List.of(
                new ReserveInventoryCommand.OrderItem(101L, 10L, 2)));
        when(reserveInventoryUseCase.execute(command)).thenReturn(new ReserveInventoryResult(true, List.of()));

        // when
        var response = api.execute(request);

        // then
        assertTrue(response.reserved());
        assertTrue(response.shortages().isEmpty());
        verify(reserveInventoryUseCase).execute(command);
    }

    @Test
    @DisplayName("재고 부족 Result의 모든 Variant별 수량 정보를 공개 응답으로 반환한다")
    void maps_shortage_result() {
        // given
        ReserveInventoryReq request = new ReserveInventoryReq(100L, List.of(
                new ReserveInventoryReq.OrderItem(101L, 10L, 3)));
        when(reserveInventoryUseCase.execute(new ReserveInventoryCommand(100L, List.of(
                new ReserveInventoryCommand.OrderItem(101L, 10L, 3)))))
                .thenReturn(new ReserveInventoryResult(false, List.of(
                        new ReserveInventoryResult.Shortage(10L, 3, 2))));

        // when
        var response = api.execute(request);

        // then
        assertFalse(response.reserved());
        assertEquals(List.of(new com.ecommerce.project.inventory.api.response.ReserveInventoryRes.Shortage(
                10L, 3, 2)), response.shortages());
    }
}
