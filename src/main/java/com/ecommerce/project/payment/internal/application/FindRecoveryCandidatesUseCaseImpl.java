package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.internal.application.command.FindRecoveryCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindRecoveryCandidatesResult;
import com.ecommerce.project.payment.internal.application.usecase.FindRecoveryCandidatesUseCase;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class FindRecoveryCandidatesUseCaseImpl implements FindRecoveryCandidatesUseCase {

    private final PaymentRepository paymentRepository;

    @Override
    @Transactional(readOnly = true)
    public FindRecoveryCandidatesResult execute(final FindRecoveryCandidatesCommand command) {
        var ids = paymentRepository.findRecoveryCandidates(command.cursor(), command.cutoff(),
                PageRequest.of(0, command.batchSize())); // 커서 이후 복구 후보 조회
        return new FindRecoveryCandidatesResult(ids);
    }
}
