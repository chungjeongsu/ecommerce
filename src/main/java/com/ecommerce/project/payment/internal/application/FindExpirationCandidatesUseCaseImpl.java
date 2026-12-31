package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.FindExpirationCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindExpirationCandidatesResult;
import com.ecommerce.project.payment.internal.application.usecase.FindExpirationCandidatesUseCase;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class FindExpirationCandidatesUseCaseImpl implements FindExpirationCandidatesUseCase {

    private final PaymentRepository paymentRepository;

    @Override
    @Transactional(readOnly = true)
    public FindExpirationCandidatesResult execute(final FindExpirationCandidatesCommand command) {
        var ids = paymentRepository.findExpirationCandidates(command.cursor(), command.cutoff(),
                PageRequest.of(0, command.batchSize())); // 커서 이후 만료 후보 조회
        return new FindExpirationCandidatesResult(ids);
    }
}
