package com.ecommerce.project.global.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitConfig(ControllerAdviceTest.TestConfig.class)
@WebAppConfiguration
class ControllerAdviceTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    @DisplayName("양수가 아닌 ID의 메서드 검증 오류는 일반화된 메시지와 400을 반환한다")
    void rejectsInvalidId(final long id) throws Exception {
        // given
        final String path = "/validation/" + id;

        // when & then
        mockMvc.perform(get(path))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"message\":\"요청 형식이 올바르지 않습니다.\"}"))
                .andExpect(result -> assertThat(result.getResolvedException())
                        .isInstanceOf(ConstraintViolationException.class));
    }

    @ParameterizedTest
    @ValueSource(longs = {1, Long.MAX_VALUE})
    @DisplayName("양수 ID는 메서드 검증을 통과한다")
    void acceptsPositiveId(final long id) throws Exception {
        // given
        final String path = "/validation/" + id;

        // when & then
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(Long.toString(id)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid", "9223372036854775808"})
    @DisplayName("숫자로 변환할 수 없는 ID는 기존 요청 오류 메시지와 400을 반환한다")
    void rejectsMalformedId(final String id) throws Exception {
        // given
        final String path = "/validation/" + id;

        // when & then
        mockMvc.perform(get(path))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"message\":\"요청 형식이 올바르지 않습니다.\"}"));
    }

    @Configuration
    @EnableWebMvc
    @Import({ControllerAdvice.class, ValidatedController.class})
    static class TestConfig {

        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }
    }

    @RestController
    @Validated
    static class ValidatedController {

        @GetMapping("/validation/{id}")
        public long validateId(@PathVariable("id") @Positive final long id) {
            return id;
        }
    }
}
