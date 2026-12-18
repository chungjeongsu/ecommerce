package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@Transactional
class RenameOptionApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("기존 옵션 이름을 변경하고 저장된 이름을 반환한다")
    void renames_option() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "rename-option@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("색상", "실버");
        Product saved = productRepository.saveAndFlush(product);
        Long optionId = saved.getOptions().get(0).getId();

        // when & then
        mockMvc.perform(patch("/products/{productId}/options/{optionId}", saved.getId(), optionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"Color"}
                                """.formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionId").value(optionId))
                .andExpect(jsonPath("$.name").value("Color"));

        Option renamed = productRepository.findForChange(saved.getId()).orElseThrow().getOptions().get(0);
        assertEquals("Color", renamed.getName());
    }

    @Test
    @DisplayName("다른 상품의 옵션 ID는 변경할 수 없다")
    void rejects_option_from_another_product() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "rename-foreign@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "노트북 거치대", null));
        Product other = Product.of(seller.getId(), "무선 마우스", null);
        other.addOption("색상", "검정");
        Product savedOther = productRepository.saveAndFlush(other);
        Long foreignOptionId = savedOther.getOptions().get(0).getId();

        // when & then
        mockMvc.perform(patch("/products/{productId}/options/{optionId}", product.getId(), foreignOptionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"Color"}
                                """.formatted(seller.getId())))
                .andExpect(status().isNotFound());
        assertEquals("색상", productRepository.findForChange(savedOther.getId())
                .orElseThrow().getOptions().get(0).getName());
    }

    @Test
    @DisplayName("대소문자만 다른 중복 옵션 이름은 저장되지 않는다")
    void rejects_duplicate_name() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "rename-duplicate@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("Color", "Silver");
        product.addOption("Size", "Medium");
        Product saved = productRepository.saveAndFlush(product);
        Long colorId = saved.getOptions().stream()
                .filter(option -> option.getName().equals("Color"))
                .findFirst().orElseThrow().getId();

        // when & then
        mockMvc.perform(patch("/products/{productId}/options/{optionId}", saved.getId(), colorId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"size"}
                                """.formatted(seller.getId())))
                .andExpect(status().isConflict());
        assertEquals("Color", productRepository.findForChange(saved.getId()).orElseThrow().getOptions().stream()
                .filter(option -> option.getId().equals(colorId))
                .findFirst().orElseThrow().getName());
    }
}
