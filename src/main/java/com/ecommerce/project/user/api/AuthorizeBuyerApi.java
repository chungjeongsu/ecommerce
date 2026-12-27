package com.ecommerce.project.user.api;

import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;

public interface AuthorizeBuyerApi {
    AuthorizeBuyerRes execute(AuthorizeBuyerReq request);
}
