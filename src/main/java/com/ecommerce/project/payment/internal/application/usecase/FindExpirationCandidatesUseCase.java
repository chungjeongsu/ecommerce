package com.ecommerce.project.payment.internal.application.usecase;

import com.ecommerce.project.payment.internal.application.command.FindExpirationCandidatesCommand;
import com.ecommerce.project.payment.internal.application.result.FindExpirationCandidatesResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface FindExpirationCandidatesUseCase {
    FindExpirationCandidatesResult execute(@NotNull @Valid FindExpirationCandidatesCommand command);
}
