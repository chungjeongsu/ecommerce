package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.AddOptionCommand;
import com.ecommerce.project.product.internal.application.result.AddOptionResult;

public interface AddOptionUseCase {
    AddOptionResult execute(AddOptionCommand command);
}
