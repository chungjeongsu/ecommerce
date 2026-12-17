package com.ecommerce.project.product.internal.presentation.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.global.exception.ControllerAdvice;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.command.AddOptionCommand;
import com.ecommerce.project.product.internal.application.command.AddOptionValueCommand;
import com.ecommerce.project.product.internal.application.command.AddVariantCommand;
import com.ecommerce.project.product.internal.application.command.CreateProductCommand;
import com.ecommerce.project.product.internal.application.command.DeleteOptionValueCommand;
import com.ecommerce.project.product.internal.application.command.DeleteOptionCommand;
import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.application.command.RenameOptionCommand;
import com.ecommerce.project.product.internal.application.command.RenameOptionValueCommand;
import com.ecommerce.project.product.internal.application.command.UpdateProductCommand;
import com.ecommerce.project.product.internal.application.command.UpdateVariantPriceCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.result.AddOptionResult;
import com.ecommerce.project.product.internal.application.result.AddOptionValueResult;
import com.ecommerce.project.product.internal.application.result.AddVariantResult;
import com.ecommerce.project.product.internal.application.result.CreateProductResult;
import com.ecommerce.project.product.internal.application.result.DeleteOptionValueResult;
import com.ecommerce.project.product.internal.application.result.DeleteOptionResult;
import com.ecommerce.project.product.internal.application.result.DeleteVariantResult;
import com.ecommerce.project.product.internal.application.result.DeleteProductResult;
import com.ecommerce.project.product.internal.application.result.RenameOptionResult;
import com.ecommerce.project.product.internal.application.result.RenameOptionValueResult;
import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeVariantStatusUseCase;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.application.usecase.AddOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.AddOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.AddVariantUseCase;
import com.ecommerce.project.product.internal.application.usecase.CreateProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteVariantUseCase;
import com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionUseCase;
import com.ecommerce.project.product.internal.application.usecase.RenameOptionValueUseCase;
import com.ecommerce.project.product.internal.application.usecase.UpdateProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.UpdateVariantPriceUseCase;
import com.ecommerce.project.product.internal.config.JacksonConfig;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.presentation.request.UpdateProductReq;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
@Import({ControllerAdvice.class, JacksonConfig.class})
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateProductUseCase createProductUseCase;

    @MockitoBean
    private AddOptionUseCase addOptionUseCase;

    @MockitoBean
    private AddOptionValueUseCase addOptionValueUseCase;

    @MockitoBean
    private AddVariantUseCase addVariantUseCase;

    @Test
    @DisplayName("옵션값 조합과 가격으로 Variant를 추가한다")
    void adds_variant() throws Exception {
        // given
        when(addVariantUseCase.execute(any(AddVariantCommand.class)))
                .thenReturn(new AddVariantResult(30L, 10L, 10000, VariantStatus.STOPPED));

        // when & then
        mockMvc.perform(post("/products/10/variants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"price\":10000,\"optionValueIds\":[11,12]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variantId").value(30))
                .andExpect(jsonPath("$.status").value("STOPPED"));
        ArgumentCaptor<AddVariantCommand> captor = ArgumentCaptor.forClass(AddVariantCommand.class);
        verify(addVariantUseCase).execute(captor.capture());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(List.of(11L, 12L), captor.getValue().optionValueIds());
    }

    @Test
    @DisplayName("음수 가격은 400을 반환한다")
    void rejects_negative_variant_price_on_create() throws Exception {
        // when & then
        mockMvc.perform(post("/products/10/variants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"price\":-1,\"optionValueIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("중복 조합은 409를 반환한다")
    void maps_duplicate_variant_combination() throws Exception {
        // given
        when(addVariantUseCase.execute(any(AddVariantCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.VARIANT_COMBINATION_DUPLICATED));

        // when & then
        mockMvc.perform(post("/products/10/variants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"price\":10000,\"optionValueIds\":[]}"))
                .andExpect(status().isConflict());
    }

    @MockitoBean
    private DeleteOptionValueUseCase deleteOptionValueUseCase;

    @MockitoBean
    private DeleteOptionUseCase deleteOptionUseCase;

    @MockitoBean
    private DeleteVariantUseCase deleteVariantUseCase;

    @MockitoBean
    private DeleteProductUseCase deleteProductUseCase;

    @Test
    @DisplayName("상품 삭제 요청은 STOPPED 상태를 반환한다")
    void deletes_product_by_stopping() throws Exception {
        // given
        when(deleteProductUseCase.execute(any(DeleteProductCommand.class)))
                .thenReturn(new DeleteProductResult(10L, ProductStatus.STOPPED));

        // when & then
        mockMvc.perform(delete("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(10))
                .andExpect(jsonPath("$.status").value("STOPPED"));
        ArgumentCaptor<DeleteProductCommand> captor = ArgumentCaptor.forClass(DeleteProductCommand.class);
        verify(deleteProductUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(10L, captor.getValue().productId());
    }

    @Test
    @DisplayName("상품이 없으면 삭제 요청은 404를 반환한다")
    void maps_missing_product_on_delete() throws Exception {
        // given
        when(deleteProductUseCase.execute(any(DeleteProductCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));

        // when & then
        mockMvc.perform(delete("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Variant 삭제 요청을 전달하고 STOPPED 상태를 반환한다")
    void deletes_variant_by_stopping() throws Exception {
        // given
        when(deleteVariantUseCase.execute(any(DeleteVariantCommand.class)))
                .thenReturn(new DeleteVariantResult(20L, VariantStatus.STOPPED));

        // when & then
        mockMvc.perform(delete("/variants/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(20))
                .andExpect(jsonPath("$.status").value("STOPPED"));
        ArgumentCaptor<DeleteVariantCommand> captor = ArgumentCaptor.forClass(DeleteVariantCommand.class);
        verify(deleteVariantUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(20L, captor.getValue().variantId());
    }

    @Test
    @DisplayName("Inventory 마감 실패는 409를 반환한다")
    void maps_inventory_close_failure_on_delete() throws Exception {
        // given
        when(deleteVariantUseCase.execute(any(DeleteVariantCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.INVENTORY_CLOSING_FAILED));

        // when & then
        mockMvc.perform(delete("/variants/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("옵션 삭제 요청을 전달하고 삭제한 ID를 반환한다")
    void deletes_option() throws Exception {
        // given
        when(deleteOptionUseCase.execute(any(DeleteOptionCommand.class))).thenReturn(new DeleteOptionResult(20L));

        // when & then
        mockMvc.perform(delete("/products/10/options/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionId").value(20));
        ArgumentCaptor<DeleteOptionCommand> captor = ArgumentCaptor.forClass(DeleteOptionCommand.class);
        verify(deleteOptionUseCase).execute(captor.capture());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(20L, captor.getValue().optionId());
    }

    @Test
    @DisplayName("Variant가 있으면 옵션 삭제 API는 409를 반환한다")
    void maps_option_in_use() throws Exception {
        // given
        when(deleteOptionUseCase.execute(any(DeleteOptionCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.OPTION_IN_USE));

        // when & then
        mockMvc.perform(delete("/products/10/options/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("옵션값 삭제 요청을 전달하고 삭제한 ID를 반환한다")
    void deletes_option_value() throws Exception {
        // given
        when(deleteOptionValueUseCase.execute(any(DeleteOptionValueCommand.class)))
                .thenReturn(new DeleteOptionValueResult(30L));

        // when & then
        mockMvc.perform(delete("/products/10/options/20/values/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionValueId").value(30));
        ArgumentCaptor<DeleteOptionValueCommand> captor = ArgumentCaptor.forClass(DeleteOptionValueCommand.class);
        verify(deleteOptionValueUseCase).execute(captor.capture());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(20L, captor.getValue().optionId());
        assertEquals(30L, captor.getValue().valueId());
    }

    @Test
    @DisplayName("마지막 옵션값 삭제는 409를 반환한다")
    void maps_last_option_value() throws Exception {
        // given
        when(deleteOptionValueUseCase.execute(any(DeleteOptionValueCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.LAST_OPTION_VALUE));

        // when & then
        mockMvc.perform(delete("/products/10/options/20/values/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("옵션값 추가 요청을 전달하고 생성된 ID를 반환한다")
    void adds_option_value() throws Exception {
        // given
        when(addOptionValueUseCase.execute(any(AddOptionValueCommand.class)))
                .thenReturn(new AddOptionValueResult(30L, "검정"));

        // when & then
        mockMvc.perform(post("/products/10/options/20/values")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"검정\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.optionValueId").value(30))
                .andExpect(jsonPath("$.name").value("검정"));

        ArgumentCaptor<AddOptionValueCommand> captor = ArgumentCaptor.forClass(AddOptionValueCommand.class);
        verify(addOptionValueUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(20L, captor.getValue().optionId());
    }

    @Test
    @DisplayName("옵션값 이름이 없거나 너무 길면 400을 반환한다")
    void rejects_invalid_option_value() throws Exception {
        // when & then
        mockMvc.perform(post("/products/10/options/20/values")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/products/10/options/20/values")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"12345678901\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("중복된 옵션값은 409를 반환한다")
    void maps_duplicate_option_value() throws Exception {
        // given
        when(addOptionValueUseCase.execute(any(AddOptionValueCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.OPTION_VALUE_NAME_DUPLICATED));

        // when & then
        mockMvc.perform(post("/products/10/options/20/values")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"Silver\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("다른 상품의 옵션은 404를 반환한다")
    void maps_foreign_option_value() throws Exception {
        // given
        when(addOptionValueUseCase.execute(any(AddOptionValueCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.OPTION_NOT_FOUND));

        // when & then
        mockMvc.perform(post("/products/10/options/99/values")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"검정\"}"))
                .andExpect(status().isNotFound());
    }

    @MockitoBean
    private RenameOptionUseCase renameOptionUseCase;

    @MockitoBean
    private RenameOptionValueUseCase renameOptionValueUseCase;

    @Test
    @DisplayName("옵션값 이름 변경 요청을 전달하고 결과를 반환한다")
    void renames_option_value() throws Exception {
        // given
        when(renameOptionValueUseCase.execute(any(RenameOptionValueCommand.class)))
                .thenReturn(new RenameOptionValueResult(30L, "Blue"));

        // when & then
        mockMvc.perform(patch("/products/10/options/20/values/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"Blue\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionValueId").value(30))
                .andExpect(jsonPath("$.name").value("Blue"));
        ArgumentCaptor<RenameOptionValueCommand> captor = ArgumentCaptor.forClass(RenameOptionValueCommand.class);
        verify(renameOptionValueUseCase).execute(captor.capture());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(20L, captor.getValue().optionId());
        assertEquals(30L, captor.getValue().valueId());
    }

    @Test
    @DisplayName("사용 중인 옵션값은 409를 반환한다")
    void maps_used_value() throws Exception {
        // given
        when(renameOptionValueUseCase.execute(any(RenameOptionValueCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.OPTION_VALUE_IN_USE));

        // when & then
        mockMvc.perform(patch("/products/10/options/20/values/30")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"Blue\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("옵션 이름 변경 요청의 경로와 본문을 전달하고 변경 결과를 반환한다")
    void renames_option() throws Exception {
        // given
        when(renameOptionUseCase.execute(any(RenameOptionCommand.class)))
                .thenReturn(new RenameOptionResult(20L, "Color"));

        // when & then
        mockMvc.perform(patch("/products/10/options/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"Color\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionId").value(20))
                .andExpect(jsonPath("$.name").value("Color"));

        ArgumentCaptor<RenameOptionCommand> captor = ArgumentCaptor.forClass(RenameOptionCommand.class);
        verify(renameOptionUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(20L, captor.getValue().optionId());
        assertEquals("Color", captor.getValue().name());
    }

    @Test
    @DisplayName("옵션 이름 변경 요청에 이름이나 판매자 ID가 없으면 400을 반환한다")
    void rejects_invalid_rename_option_request() throws Exception {
        // when & then
        mockMvc.perform(patch("/products/10/options/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/products/10/options/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Color\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("상품에 속하지 않은 옵션 ID는 404를 반환한다")
    void maps_foreign_option_to_not_found() throws Exception {
        // given
        when(renameOptionUseCase.execute(any(RenameOptionCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.OPTION_NOT_FOUND));

        // when & then
        mockMvc.perform(patch("/products/10/options/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"Color\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("옵션 추가 요청을 전달하고 생성된 옵션과 값을 반환한다")
    void adds_option() throws Exception {
        // given
        when(addOptionUseCase.execute(any(AddOptionCommand.class)))
                .thenReturn(new AddOptionResult(30L, "색상", List.of(
                        new AddOptionResult.Value(31L, "실버"), new AddOptionResult.Value(32L, "검정"))));

        // when & then
        mockMvc.perform(post("/products/10/options")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"색상\",\"values\":[\"실버\",\"검정\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.optionId").value(30))
                .andExpect(jsonPath("$.values[0].optionValueId").value(31));

        ArgumentCaptor<AddOptionCommand> captor = ArgumentCaptor.forClass(AddOptionCommand.class);
        verify(addOptionUseCase).execute(captor.capture());
        assertEquals(10L, captor.getValue().productId());
        assertEquals(List.of("실버", "검정"), captor.getValue().values());
    }

    @Test
    @DisplayName("값이 없는 옵션 추가 요청은 400을 반환한다")
    void rejects_option_without_values() throws Exception {
        // when & then
        mockMvc.perform(post("/products/10/options")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"색상\",\"values\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @MockitoBean
    private UpdateProductUseCase updateProductUseCase;

    @MockitoBean
    private UpdateVariantPriceUseCase updateVariantPriceUseCase;

    @MockitoBean
    private ChangeVariantStatusUseCase changeVariantStatusUseCase;

    @MockitoBean
    private ChangeProductStatusUseCase changeProductStatusUseCase;

    @Test
    @DisplayName("상품 상태 변경 요청을 전달하고 변경된 상태를 반환한다")
    void changes_product_status() throws Exception {
        // given
        when(changeProductStatusUseCase.execute(any(ChangeProductStatusCommand.class)))
                .thenReturn(new ChangeProductStatusResult(10L, ProductStatus.ON_SALE));

        // when & then
        mockMvc.perform(patch("/products/10/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"status\":\"ON_SALE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(10))
                .andExpect(jsonPath("$.status").value("ON_SALE"));
        ArgumentCaptor<ChangeProductStatusCommand> captor =
                ArgumentCaptor.forClass(ChangeProductStatusCommand.class);
        verify(changeProductStatusUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(10L, captor.getValue().productId());
    }

    @Test
    @DisplayName("재개 조건이 부족하면 409를 반환한다")
    void maps_product_status_conflict() throws Exception {
        // given
        when(changeProductStatusUseCase.execute(any(ChangeProductStatusCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT));

        // when & then
        mockMvc.perform(patch("/products/10/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"status\":\"ON_SALE\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("상품 등록 요청을 UseCase에 전달하고 생성된 상품을 반환한다")
    void creates_product() throws Exception {
        // given
        when(createProductUseCase.execute(any(CreateProductCommand.class)))
                .thenReturn(new CreateProductResult(10L, 1L, "노트북 거치대", null, ProductStatus.STOPPED));

        // when & then
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"노트북 거치대\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId").value(10))
                .andExpect(jsonPath("$.sellerId").value(1))
                .andExpect(jsonPath("$.name").value("노트북 거치대"))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        ArgumentCaptor<CreateProductCommand> captor = ArgumentCaptor.forClass(CreateProductCommand.class);
        verify(createProductUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals("노트북 거치대", captor.getValue().name());
    }

    @Test
    @DisplayName("상품 등록에 판매자 ID나 상품명이 없으면 400을 반환한다")
    void rejects_missing_create_fields() throws Exception {
        // when & then
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"노트북 거치대\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("상품명만 수정하는 PATCH 요청을 UseCase에 전달하고 결과를 반환한다")
    void updates_name_with_patch_request() throws Exception {
        // given
        when(updateProductUseCase.execute(any(UpdateProductCommand.class)))
                .thenReturn(new UpdateProductResult(10L, "새 상품", "기존 설명", ProductStatus.STOPPED));

        // when & then
        mockMvc.perform(patch("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": 1,
                                  "name": "새 상품"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(10))
                .andExpect(jsonPath("$.name").value("새 상품"))
                .andExpect(jsonPath("$.description").value("기존 설명"))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        ArgumentCaptor<UpdateProductCommand> captor = ArgumentCaptor.forClass(UpdateProductCommand.class);
        verify(updateProductUseCase).execute(captor.capture());
        assertTrue(captor.getValue().name().isPresent());
        assertFalse(captor.getValue().description().isPresent());
    }

    @Test
    @DisplayName("description null은 명시적 null로 UseCase에 전달한다")
    void keeps_explicit_null_description() throws Exception {
        // given
        when(updateProductUseCase.execute(any(UpdateProductCommand.class)))
                .thenReturn(new UpdateProductResult(10L, "기존 상품", null, ProductStatus.STOPPED));

        // when & then
        mockMvc.perform(patch("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": 1,
                                  "description": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(nullValue()));

        ArgumentCaptor<UpdateProductCommand> captor = ArgumentCaptor.forClass(UpdateProductCommand.class);
        verify(updateProductUseCase).execute(captor.capture());
        assertTrue(captor.getValue().description().isPresent());
        assertTrue(captor.getValue().description().isNull());
    }

    @Test
    @DisplayName("판매자 ID가 없으면 400을 반환한다")
    void rejects_missing_seller_id() throws Exception {
        // when & then
        mockMvc.perform(patch("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"새 상품\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("sellerId sellerId는 필수입니다."));
    }

    @Test
    @DisplayName("UseCase의 상품 없음 오류를 404로 반환한다")
    void maps_product_not_found_to_not_found() throws Exception {
        // given
        when(updateProductUseCase.execute(any(UpdateProductCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));

        // when & then
        mockMvc.perform(patch("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"새 상품\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("상품을 찾을 수 없습니다."));
    }

    @Test
    @DisplayName("도메인 입력 예외를 400으로 반환한다")
    void maps_domain_validation_error_to_bad_request() throws Exception {
        // given
        when(updateProductUseCase.execute(any(UpdateProductCommand.class)))
                .thenThrow(new IllegalArgumentException("상품명은 3자 이상 12자 이하이어야 합니다."));

        // when & then
        mockMvc.perform(patch("/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"a\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상품명은 3자 이상 12자 이하이어야 합니다."));
    }

    @Test
    @DisplayName("잘못된 상품 ID 형식은 400을 반환한다")
    void rejects_invalid_product_id_format() throws Exception {
        // when & then
        mockMvc.perform(patch("/products/not-a-number")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"name\":\"새 상품\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant 가격을 변경하고 변경 결과를 반환한다")
    void updates_variant_price() throws Exception {
        // given
        when(updateVariantPriceUseCase.execute(any(UpdateVariantPriceCommand.class)))
                .thenReturn(new UpdateVariantPriceResult(20L, 12000, com.ecommerce.project.product.internal.domain.VariantStatus.STOPPED));

        // when & then
        mockMvc.perform(patch("/variants/20/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": 1,
                                  "price": 12000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(20))
                .andExpect(jsonPath("$.price").value(12000))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        ArgumentCaptor<UpdateVariantPriceCommand> captor = ArgumentCaptor.forClass(UpdateVariantPriceCommand.class);
        verify(updateVariantPriceUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(20L, captor.getValue().variantId());
        assertEquals(12000, captor.getValue().price());
    }

    @Test
    @DisplayName("Variant 가격 변경 요청의 판매자 ID가 없으면 400을 반환한다")
    void rejects_missing_variant_price_seller_id() throws Exception {
        // when & then
        mockMvc.perform(patch("/variants/20/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\":12000}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant 가격이 음수이면 400을 반환한다")
    void rejects_negative_variant_price() throws Exception {
        // when & then
        mockMvc.perform(patch("/variants/20/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"price\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant 상태를 변경하고 변경 결과를 반환한다")
    void changes_variant_status() throws Exception {
        // given
        when(changeVariantStatusUseCase.execute(any(ChangeVariantStatusCommand.class)))
                .thenReturn(new ChangeVariantStatusResult(20L, VariantStatus.ACTIVE));

        // when & then
        mockMvc.perform(patch("/variants/20/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": 1,
                                  "status": "ACTIVE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(20))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        ArgumentCaptor<ChangeVariantStatusCommand> captor =
                ArgumentCaptor.forClass(ChangeVariantStatusCommand.class);
        verify(changeVariantStatusUseCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().sellerId());
        assertEquals(20L, captor.getValue().variantId());
        assertEquals(VariantStatus.ACTIVE, captor.getValue().status());
    }

    @Test
    @DisplayName("Variant 상태 변경 요청에 status가 없으면 400을 반환한다")
    void rejects_missing_variant_status() throws Exception {
        // when & then
        mockMvc.perform(patch("/variants/20/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant 상태 변경 요청의 ID 형식이 잘못되면 400을 반환한다")
    void rejects_invalid_variant_status_id_format() throws Exception {
        // when & then
        mockMvc.perform(patch("/variants/not-a-number/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"status\":\"ACTIVE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant 상태를 변경할 수 없으면 400을 반환한다")
    void maps_invalid_variant_status_change_to_bad_request() throws Exception {
        // given
        when(changeVariantStatusUseCase.execute(any(ChangeVariantStatusCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST));

        // when & then
        mockMvc.perform(patch("/variants/20/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"status\":\"ACTIVE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Variant가 없으면 상태 변경 API가 404를 반환한다")
    void maps_variant_status_not_found_to_not_found() throws Exception {
        // given
        when(changeVariantStatusUseCase.execute(any(ChangeVariantStatusCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));

        // when & then
        mockMvc.perform(patch("/variants/20/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Variant가 없으면 404를 반환한다")
    void maps_variant_not_found_to_not_found() throws Exception {
        // given
        when(updateVariantPriceUseCase.execute(any(UpdateVariantPriceCommand.class)))
                .thenThrow(new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));

        // when & then
        mockMvc.perform(patch("/variants/20/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"price\":12000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Variant를 찾을 수 없습니다."));
    }
}
