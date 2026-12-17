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
class RenameOptionValueApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("사용하지 않는 옵션값의 이름을 변경하고 저장한다")
    void renames_unused_value() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "rename-value@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("Color", "Silver", "Black");
        Product saved = productRepository.saveAndFlush(product);
        Option option = saved.getOptions().get(0);
        Long valueId = option.getOptionValues().get(1).getId();

        // when & then
        mockMvc.perform(patch("/products/{productId}/options/{optionId}/values/{valueId}",
                        saved.getId(), option.getId(), valueId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"name\":\"Blue\"}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionValueId").value(valueId))
                .andExpect(jsonPath("$.name").value("Blue"));
        assertEquals("Blue", productRepository.findForChange(saved.getId()).orElseThrow()
                .getOptions().get(0).getOptionValues().get(1).getName());
    }
}
