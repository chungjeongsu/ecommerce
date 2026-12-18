package com.ecommerce.project.product.internal.application.usecase;

import com.ecommerce.project.product.internal.application.command.RenameOptionCommand;
import com.ecommerce.project.product.internal.application.result.RenameOptionResult;

public interface RenameOptionUseCase {
    RenameOptionResult execute(RenameOptionCommand command);
}
