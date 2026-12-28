package com.ecommerce.project.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.MySQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class MySqlDataJpaTestConfiguration {

    private static final MySQLContainer<?> mySQL = new MySQLContainer<>("mysql:8.4")
                .withCommand("--max-connections=300")
                .withDatabaseName("ecommerce_test")
                .withUsername("test")
                .withPassword("test");

    static {
        mySQL.start();
    }

    @Bean
    DynamicPropertyRegistrar mysqlProperties() {
        return registry -> {
            registry.add("spring.datasource.url", mySQL::getJdbcUrl);
            registry.add("spring.datasource.username", mySQL::getUsername);
            registry.add("spring.datasource.password", mySQL::getPassword);
        };
    }
}
