package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.RenameOptionValueCommand;
import com.ecommerce.project.product.internal.application.result.RenameOptionValueResult;

public interface RenameOptionValueUseCase {
    RenameOptionValueResult execute(RenameOptionValueCommand command);
}
