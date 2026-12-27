package com.ecommerce.project.payment.internal.application.command;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record FindExpirationCandidatesCommand(
        @Min(0) long cursor,
        @NotNull LocalDateTime cutoff,
        @Min(1) int batchSize) {
}
