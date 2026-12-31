package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase;
import com.ecommerce.project.order.internal.application.usecase.ExpireOrdersUseCase;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExpireOrdersUseCaseImpl implements ExpireOrdersUseCase {

    private final OrderRepository orderRepository;
    private final ExpireOrderUseCase expireOrderUseCase;
    private final Clock clock;

    @Override
    public void execute() {
        LocalDateTime currentTime = LocalDateTime.now(clock);
        List<Long> candidates = orderRepository.findExpiredCandidateIds(currentTime);
        processCandidates(candidates, currentTime);
    }

    private void processCandidates(final List<Long> candidates, final LocalDateTime currentTime) {
        for (Long orderId : candidates) {
            expire(orderId, currentTime);
        }
    }

    private void expire(final Long orderId, final LocalDateTime currentTime) {
        try {
            expireOrderUseCase.execute(new ExpireOrderCommand(orderId, currentTime));
        } catch (Exception exception) {
            log.error("주문 만료 처리 실패: orderId={}", orderId, exception);
        }
    }
}
