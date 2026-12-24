package com.ecommerce.project.user.api;

import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;

public interface UserApi {

    /** 활성 구매자만 허용한다. 요청 또는 ID가 null이거나 사용자가 없거나 탈퇴했거나 판매자이면 거부한다. */
    AuthorizeBuyerRes authorizeBuyer(AuthorizeBuyerReq request);

    AuthorizeSellerRes authorizeSeller(AuthorizeSellerReq request);
}
