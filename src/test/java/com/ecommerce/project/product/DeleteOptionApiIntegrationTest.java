package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.persistence.EntityManager;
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
class DeleteOptionApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private EntityManager entityManager;

    @Test
    @DisplayName("옵션과 옵션값을 삭제하고 재조회하면 모두 사라진다")
    void deletes_option_and_values() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-option@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("Color", "Silver", "Black");
        Product saved = productRepository.saveAndFlush(product);
        Long productId = saved.getId();
        Long optionId = saved.getOptions().get(0).getId();
        entityManager.clear();

        // when & then
        mockMvc.perform(delete("/products/{productId}/options/{optionId}", productId, optionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionId").value(optionId));
        entityManager.clear();
        assertEquals(0, productRepository.findForChange(productId).orElseThrow().getOptions().size());
    }
}
