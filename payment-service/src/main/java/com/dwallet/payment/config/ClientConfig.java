package com.dwallet.payment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties(SimulatorProperties.class)
public class ClientConfig {

    //bên gọi phải chờ lâu hơn tổng hai khoảng này cộng thời gian chờ database, nếu không sẽ bỏ đi trước
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(2);

    @Bean
    public RestClient simulatorRestClient(RestClient.Builder builder, SimulatorProperties properties) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build());
        factory.setReadTimeout(READ_TIMEOUT);
        return builder
                .baseUrl(properties.url())
                .defaultHeader("X-Api-Key", properties.apiKey())
                .requestFactory(factory)
                .build();
    }

}
