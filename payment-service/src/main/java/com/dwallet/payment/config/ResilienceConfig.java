package com.dwallet.payment.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

//cổng thanh toán lỗi liên tục thì tạm ngừng gọi, để request không phải xếp hàng chờ hết giờ
@Configuration
public class ResilienceConfig {

    //quá nửa trong 20 lời gọi gần nhất bị lỗi thì ngừng 10 giây, rồi thử lại vài lời gọi
    @Bean
    public CircuitBreaker simulatorCircuitBreaker() {
        return CircuitBreaker.of("payment-simulator", CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build());
    }

}
