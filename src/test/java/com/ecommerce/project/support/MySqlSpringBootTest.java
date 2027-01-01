package com.ecommerce.project.support;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.context.jdbc.SqlMergeMode;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(TYPE)
@Retention(RUNTIME)
@org.springframework.test.context.bean.override.mockito.MockitoBean(types = com.ecommerce.project.payment.internal.infra.client.PgClient.class)
@Documented
@SpringBootTest(properties = "order.expiration-scheduler.enabled=false")
@Import(MySqlDataJpaTestConfiguration.class)
@Sql(
        scripts = "classpath:sql/cleanup.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD,
        config = @SqlConfig(
                transactionMode = SqlConfig.TransactionMode.ISOLATED
        )
)
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
public @interface MySqlSpringBootTest {
}
