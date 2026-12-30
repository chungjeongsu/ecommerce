package com.ecommerce.project.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class CreateInventoryApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired ProductRepository productRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired PlatformTransactionManager transactionManager;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 10})
    @DisplayName("재고는 수량을 보존한 CLOSED로 등록하고 중복 생성은 기존 재고를 유지한다")
    void creates_once(int quantity) throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-create-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
            Product product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(10000, java.util.List.of());

            productRepository.saveAndFlush(product);
            return new Long[] {seller.getId(), variant.getId()};
        });
        Long sellerId = ids[0];
        Long variantId = ids[1];
        String body = "{\"sellerId\":%d,\"totalQuantity\":%d}".formatted(sellerId, quantity);

        // when & then
        mockMvc.perform(post("/variants/{variantId}/inventory", variantId)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inventoryId").isNumber())
                .andExpect(jsonPath("$.totalQuantity").value(quantity))
                .andExpect(jsonPath("$.status").value("CLOSED"));
        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            var inventory = inventoryRepository.findByVariantId(variantId).orElseThrow();
            assertEquals(variantId, inventory.getVariantId());
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> inventory.reserve(1L, 1L, 1));
        });
        Long id = inventoryRepository.findByVariantId(variantId).orElseThrow().getId();
        mockMvc.perform(post("/variants/{variantId}/inventory", variantId)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        assertEquals(id, inventoryRepository.findByVariantId(variantId).orElseThrow().getId());
    }

    @Test
    @DisplayName("삭제된 Variant의 재고 생성은 거절한다")
    void creates_closed_for_stopped_variant() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(User.of(
                "seller", "inventory-stopped-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        product.deleteVariant(variant);
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(post("/variants/{variantId}/inventory", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":0}".formatted(seller.getId())))
                .andExpect(status().isConflict());
        org.junit.jupiter.api.Assertions.assertTrue(inventoryRepository.findByVariantId(variant.getId()).isEmpty());
    }

    @Test
    @DisplayName("판매자 권한과 Variant 소유권 및 존재 여부를 검증한다")
    void rejects_invalid_actor_or_variant() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(User.of(
                "seller", "inventory-owner-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
        User other = userRepository.saveAndFlush(User.of(
                "other", "inventory-other-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
        User buyer = userRepository.saveAndFlush(User.of(
                "buyer", "inventory-buyer-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.BUYER));
        Product product = Product.of(seller.getId(), "Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(post("/variants/{variantId}/inventory", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":1}".formatted(buyer.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/variants/{variantId}/inventory", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":1}".formatted(other.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/variants/999999/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":1}".formatted(seller.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("잘못된 Variant 경로와 재고 생성 본문을 거부한다")
    void rejects_invalid_path_and_request_body() throws Exception {
        // given
        String validBody = "{\"sellerId\":1,\"totalQuantity\":1}";

        // when & then
        mockMvc.perform(post("/variants/0/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/variants/1/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1,\"totalQuantity\":-1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/variants/1/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":0,\"totalQuantity\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/variants/1/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("같은 Variant의 동시 생성은 한 건만 저장하고 나머지는 중복 오류를 반환한다")
    void concurrent_creation_saves_only_one_inventory() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-race-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
            Product product = Product.of(seller.getId(), "Race item", null);
            var variant = product.addVariant(10000, java.util.List.of());

            productRepository.saveAndFlush(product);
            return new Long[] {seller.getId(), variant.getId()};
        });
        Long sellerId = ids[0];
        Long variantId = ids[1];
        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    try {
                        start.await(10, TimeUnit.SECONDS);
                        mockMvc.perform(post("/variants/{variantId}/inventory", variantId)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content("{\"sellerId\":%d,\"totalQuantity\":10}".formatted(sellerId)))
                                    .andExpect(result -> {
                                        if (result.getResponse().getStatus() == 201) created.incrementAndGet();
                                        else if (result.getResponse().getStatus() == 409) {
                                            assertTrue(result.getResponse().getContentAsString()
                                                            .contains("Variant의 재고가 이미 존재합니다."),
                                                    "고유 제약 충돌을 중복 재고 오류로 변환해야 합니다.");
                                            conflicts.incrementAndGet();
                                        } else {
                                            throw new AssertionError("예상하지 못한 HTTP 상태: "
                                                    + result.getResponse().getStatus());
                                        }
                                    });
                    } catch (Exception exception) {
                        throw new RuntimeException(exception);
                    }
                }));
            }
            start.countDown();
            for (Future<?> future : futures) future.get(30, TimeUnit.SECONDS);
        }

        // then
        assertEquals(1, created.get());
        assertEquals(1, conflicts.get());
        assertEquals(1L, inventoryRepository.findByVariantId(variantId).stream().count());
        assertEquals(variantId, inventoryRepository.findByVariantId(variantId).orElseThrow().getVariantId());
    }

}
