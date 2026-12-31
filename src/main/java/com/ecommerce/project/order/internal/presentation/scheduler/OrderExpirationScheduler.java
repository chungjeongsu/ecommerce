package com.ecommerce.project.order.internal.presentation.scheduler;

import com.ecommerce.project.order.internal.application.usecase.ExpireOrdersUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "order.expiration-scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrderExpirationScheduler {

    private final ExpireOrdersUseCase expireOrdersUseCase;

    @Scheduled(fixedDelayString = "${order.expiration-scheduler.fixed-delay:60s}")
    public void expireOrders() {
        try {
            expireOrdersUseCase.execute();
        } catch (Exception exception) {
            log.error("주문 만료 스케줄 실행에 실패했습니다.", exception);
        }
    }
}
