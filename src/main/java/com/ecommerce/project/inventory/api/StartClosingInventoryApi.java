package com.ecommerce.project.inventory.api;

import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.api.response.StartClosingInventoryRes;

public interface StartClosingInventoryApi {
    StartClosingInventoryRes execute(StartClosingInventoryReq request);
}
