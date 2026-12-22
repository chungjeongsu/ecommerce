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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@Import(CreateInventoryApiIntegrationTest.InventoryReadBarrierConfiguration.class)
class CreateInventoryApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired ProductRepository productRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired InventoryReadBarrier inventoryReadBarrier;

    @Test
    @DisplayName("활성 Variant에 재고를 생성하고 중복 생성은 기존 재고를 유지한다")
    void creates_once() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-create-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
            Product product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(10000, java.util.List.of());
            product.activateVariant(variant);
            productRepository.saveAndFlush(product);
            return new Long[] {seller.getId(), variant.getId()};
        });
        Long sellerId = ids[0];
        Long variantId = ids[1];
        String body = "{\"sellerId\":%d,\"totalQuantity\":10}".formatted(sellerId);

        // when & then
        mockMvc.perform(post("/variants/{variantId}/inventory", variantId)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inventoryId").isNumber())
                .andExpect(jsonPath("$.totalQuantity").value(10))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        Long id = inventoryRepository.findByVariantId(variantId).orElseThrow().getId();
        mockMvc.perform(post("/variants/{variantId}/inventory", variantId)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        assertEquals(id, inventoryRepository.findByVariantId(variantId).orElseThrow().getId());
    }

    @Test
    @DisplayName("중지된 Variant의 재고는 종료 상태로 생성한다")
    void creates_closed_for_stopped_variant() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(User.of(
                "seller", "inventory-stopped-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(post("/variants/{variantId}/inventory", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":0}".formatted(seller.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        assertEquals(InventoryStatus.CLOSED, inventoryRepository.findByVariantId(variant.getId()).orElseThrow().getStatus());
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
            product.activateVariant(variant);
            productRepository.saveAndFlush(product);
            return new Long[] {seller.getId(), variant.getId()};
        });
        Long sellerId = ids[0];
        Long variantId = ids[1];
        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        inventoryReadBarrier.synchronizeEmptyReadsFor(variantId);

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    try {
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
            try {
                assertTrue(inventoryReadBarrier.awaitEmptyReads(15, TimeUnit.SECONDS),
                        "두 요청이 DB에서 재고 없음 결과를 얻은 뒤 저장을 진행해야 합니다.");
                inventoryReadBarrier.allowInsert();
                for (Future<?> future : futures) future.get(30, TimeUnit.SECONDS);
            } finally {
                inventoryReadBarrier.allowInsert();
            }
        }

        // then
        assertEquals(1, created.get());
        assertEquals(1, conflicts.get());
        assertEquals(1L, inventoryRepository.findByVariantId(variantId).stream().count());
        assertEquals(variantId, inventoryRepository.findByVariantId(variantId).orElseThrow().getVariantId());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class InventoryReadBarrierConfiguration {

        @Bean
        InventoryReadBarrier inventoryReadBarrier() {
            return new InventoryReadBarrier();
        }

        @Bean
        static BeanPostProcessor inventoryRepositoryReadBarrierPostProcessor(InventoryReadBarrier barrier) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(final Object bean, final String beanName)
                        throws BeansException {
                    if (!(bean instanceof InventoryRepository)) return bean;

                    ProxyFactory proxyFactory = new ProxyFactory(bean);
                    proxyFactory.addAdvice((MethodInterceptor) invocation -> {
                        Object result = invocation.proceed();
                        if ("findByVariantId".equals(invocation.getMethod().getName())
                                && result instanceof Optional<?> inventory) {
                            barrier.afterRead((Long) invocation.getArguments()[0], inventory);
                        }
                        return result;
                    });
                    return proxyFactory.getProxy();
                }
            };
        }
    }

    static class InventoryReadBarrier {
        private volatile Long variantId;
        private volatile CountDownLatch emptyReads = new CountDownLatch(0);
        private volatile CountDownLatch allowInsert = new CountDownLatch(0);

        void synchronizeEmptyReadsFor(final Long variantId) {
            this.variantId = variantId;
            this.emptyReads = new CountDownLatch(2);
            this.allowInsert = new CountDownLatch(1);
        }

        void afterRead(final Long readVariantId, final Optional<?> inventory) throws InterruptedException {
            CountDownLatch currentEmptyReads = emptyReads;
            CountDownLatch currentAllowInsert = allowInsert;
            if (variantId != null && variantId.equals(readVariantId) && inventory.isEmpty()) {
                currentEmptyReads.countDown();
                if (!currentAllowInsert.await(15, TimeUnit.SECONDS)) {
                    throw new AssertionError("두 요청의 재고 조회 완료 대기 시간 초과");
                }
            }
        }

        boolean awaitEmptyReads(final long timeout, final TimeUnit unit) throws InterruptedException {
            return emptyReads.await(timeout, unit);
        }

        void allowInsert() {
            allowInsert.countDown();
        }
    }
}
