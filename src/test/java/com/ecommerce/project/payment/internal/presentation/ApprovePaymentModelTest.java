package com.ecommerce.project.payment.internal.presentation;

import static org.assertj.core.api.Assertions.*;
import com.ecommerce.project.payment.internal.presentation.request.ApprovePaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.ApprovePaymentRes;
import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;

class ApprovePaymentModelTest {
    @Test @DisplayName("요청은 경로 식별자와 본문 값으로 Command를 만들고 결과는 공개 응답으로 변환한다")
    void conversion() {
        // given
        var request=new ApprovePaymentReq(2L,"key");
        var result=new ApprovePaymentResult(1L,3L,100,PaymentStatus.DONE);
        // when & then
        assertThat(request.toCommand(1L)).isEqualTo(new ApprovePaymentCommand(1L,2L,"key"));
        assertThat(ApprovePaymentRes.from(result)).isEqualTo(new ApprovePaymentRes(1L,3L,100,PaymentStatus.DONE));
    }
    @Test @DisplayName("구매자와 결제 키의 필수값 범위를 검증한다")
    void validation() {
        // given
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            var validator=factory.getValidator();
            // when & then
            assertThat(validator.validate(new ApprovePaymentReq(1L,"k".repeat(200)))).isEmpty();
            for(var request:java.util.List.of(new ApprovePaymentReq(null,"key"),new ApprovePaymentReq(0L,"key"),new ApprovePaymentReq(-1L,"key"),new ApprovePaymentReq(1L,null),new ApprovePaymentReq(1L," "),new ApprovePaymentReq(1L,"k".repeat(201)))) {
                assertThat(validator.validate(request)).isNotEmpty();
            }
        }
    }
}
