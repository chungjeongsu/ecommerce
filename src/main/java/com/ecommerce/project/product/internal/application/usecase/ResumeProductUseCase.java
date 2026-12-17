package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.ResumeProductCommand;
import com.ecommerce.project.product.internal.application.result.ResumeProductResult;

public interface ResumeProductUseCase {
    ResumeProductResult execute(ResumeProductCommand command);
}
