package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.product.internal.application.command.RestoreProductCommand;
import com.ecommerce.project.product.internal.application.command.RestoreVariantCommand;
import com.ecommerce.project.product.internal.application.usecase.RestoreProductUseCase;
import com.ecommerce.project.product.internal.application.usecase.RestoreVariantUseCase;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import jakarta.validation.ConstraintViolationException;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class RestoreCommandValidationTest {
    static Stream<RestoreProductCommand> invalidProducts() {
        return Stream.of(null, new RestoreProductCommand(null, 1L),
                new RestoreProductCommand(0L, 1L), new RestoreProductCommand(-1L, 1L),
                new RestoreProductCommand(1L, null), new RestoreProductCommand(1L, 0L),
                new RestoreProductCommand(1L, -1L));
    }

    static Stream<RestoreVariantCommand> invalidVariants() {
        return Stream.of(null, new RestoreVariantCommand(null, 1L),
                new RestoreVariantCommand(0L, 1L), new RestoreVariantCommand(-1L, 1L),
                new RestoreVariantCommand(1L, null), new RestoreVariantCommand(1L, 0L),
                new RestoreVariantCommand(1L, -1L));
    }

    @ParameterizedTest
    @MethodSource("invalidProducts")
    @DisplayName("상품 복구의 잘못된 Command는 Spring 직접 호출에서 외부 호출 전에 거절한다")
    void rejectsInvalidProductBeforeAnyInteraction(RestoreProductCommand command) {
        // given
        var repository = mock(ProductRepository.class);
        var authorization = mock(AuthorizeSellerApi.class);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MethodValidationPostProcessor.class);
            context.registerBean(RestoreProductUseCaseImpl.class,
                    () -> new RestoreProductUseCaseImpl(repository, authorization));
            context.refresh();
            var useCase = context.getBean(RestoreProductUseCase.class);
            // when & then
            assertThrows(ConstraintViolationException.class, () -> useCase.execute(command));
            verifyNoInteractions(repository, authorization);
        }
    }

    @ParameterizedTest
    @MethodSource("invalidVariants")
    @DisplayName("Variant 복구의 잘못된 Command는 Spring 직접 호출에서 외부 호출 전에 거절한다")
    void rejectsInvalidVariantBeforeAnyInteraction(RestoreVariantCommand command) {
        // given
        var repository = mock(ProductRepository.class);
        var authorization = mock(AuthorizeSellerApi.class);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MethodValidationPostProcessor.class);
            context.registerBean(RestoreVariantUseCaseImpl.class,
                    () -> new RestoreVariantUseCaseImpl(repository, authorization));
            context.refresh();
            var useCase = context.getBean(RestoreVariantUseCase.class);
            // when & then
            assertThrows(ConstraintViolationException.class, () -> useCase.execute(command));
            verifyNoInteractions(repository, authorization);
        }
    }
}
