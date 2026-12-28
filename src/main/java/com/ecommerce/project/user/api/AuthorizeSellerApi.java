package com.ecommerce.project.user.api;

import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;

public interface AuthorizeSellerApi {
    /**
     * 사용자 ID로 활성 판매자 자격을 확인한다. 세션 인증과 리소스 소유권 검증은 별도로 수행한다.
     * 요청 또는 ID가 없거나 해당 자격이 없으면 false를 반환하며, 조회 장애는 전파한다.
     */
    AuthorizeSellerRes execute(AuthorizeSellerReq request);
}
