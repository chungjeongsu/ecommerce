package com.ecommerce.project.product.internal.application;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RestoreVariantCommand;
import com.ecommerce.project.product.internal.domain.*;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
class RestoreVariantUseCaseImplTest {
 @ParameterizedTest
 @ValueSource(ints={0,2,3,4,5,6,7,8})
 @DisplayName("복구는 권한·존재·소유권·삭제 상태·불변식을 검증하고 해당 대상만 복구한다")
 void restoresOrRejects(int scenario) {
  // given
  var repository=mock(ProductRepository.class);
  var authorization=mock(AuthorizeSellerApi.class);
  var useCase=new RestoreVariantUseCaseImpl(repository,authorization);
  var product=Product.of(1L,"복구상품",null);
  var variant=product.addVariant(100,List.of());
  ReflectionTestUtils.setField(product,"id",10L);
  ReflectionTestUtils.setField(variant,"id",10L);
  product.deleteVariant(variant);
  if(scenario==6) product.delete(); if(scenario==5) product.restoreVariant(variant);
  if(scenario==7) ReflectionTestUtils.setField(variant,"price",-1);
  when(authorization.execute(any())).thenReturn(new AuthorizeSellerRes(scenario!=2));
  when(repository.findByVariantIdForChange(10L)).thenReturn(scenario==3?Optional.empty():Optional.of(product));
  if(scenario==8) ReflectionTestUtils.setField(variant,"id",11L);
  var command=new RestoreVariantCommand(scenario==4?2L:1L,10L);
  // when & then
  if(scenario==0 ) {
   var result=useCase.execute(command);
   assertEquals(VariantStatus.ACTIVE,result.status());
   assertEquals(ProductStatus.ACTIVE,product.getStatus());
   verify(repository).saveAndFlush(product);
  } else if(scenario==7) {
   assertThrows(IllegalArgumentException.class,()->useCase.execute(command));
   verify(repository,never()).saveAndFlush(any());
  } else {
   var error=assertThrows(BusinessException.class,()->useCase.execute(command));
   var expected=switch(scenario) {
    case 2 -> ProductErrorCode.SELLER_NOT_AUTHORIZED;
    case 3, 8 -> ProductErrorCode.VARIANT_NOT_FOUND;
    case 4 -> ProductErrorCode.PRODUCT_OWNER_MISMATCH;
    case 6 -> ProductErrorCode.PRODUCT_DELETED;
    default -> ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST;
   };
   assertEquals(expected,error.getErrorCode());
   verify(repository,never()).saveAndFlush(any());
  }
 }
}
