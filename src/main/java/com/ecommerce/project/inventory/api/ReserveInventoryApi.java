package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface ReserveInventoryApi {
    ReserveInventoryRes execute(@NotNull @Valid ReserveInventoryReq request);
}
