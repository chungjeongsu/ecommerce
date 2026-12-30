package com.ecommerce.project.inventory.api;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes;
public interface GetOrderReservationStatusApi {
    GetOrderReservationStatusRes execute(GetOrderReservationStatusReq request);
}
