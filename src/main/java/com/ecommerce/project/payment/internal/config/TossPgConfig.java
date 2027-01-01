package com.ecommerce.project.payment.internal.config;

import java.net.http.HttpClient;
import com.ecommerce.project.payment.internal.infra.client.TossPgClientImpl;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TossPgProperties.class)
public class TossPgConfig {
    @Bean
    public TossPgClientImpl tossPgClient(TossPgProperties properties) {
        var http = HttpClient.newBuilder().connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(properties.responseTimeout());
        var client = RestClient.builder().baseUrl(properties.baseUrl().toString())
                .requestFactory(factory)
                .defaultHeaders(headers -> headers.setBasicAuth(properties.secretKey(), ""))
                .build();
        return new TossPgClientImpl(client);
    }
}
