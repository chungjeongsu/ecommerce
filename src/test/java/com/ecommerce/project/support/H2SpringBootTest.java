package com.ecommerce.project.support;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.context.SpringBootTest;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(TYPE)
@Retention(RUNTIME)
@org.springframework.test.context.bean.override.mockito.MockitoBean(types = com.ecommerce.project.payment.internal.infra.client.PgClient.class)
@Documented
@SpringBootTest
@AutoConfigureTestDatabase(replace = Replace.ANY)
public @interface H2SpringBootTest {
}
