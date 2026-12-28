package com.ecommerce.project.payment.internal.application.usecase;

import com.ecommerce.project.payment.internal.application.command.FindRecoveryCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindRecoveryCandidatesResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface FindRecoveryCandidatesUseCase {
    FindRecoveryCandidatesResult execute(@NotNull @Valid FindRecoveryCandidatesCommand command);
}
