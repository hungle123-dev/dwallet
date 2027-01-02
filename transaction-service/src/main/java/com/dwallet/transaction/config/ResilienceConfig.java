package com.dwallet.transaction.config;

import com.dwallet.transaction.application.exception.UserServiceRejectedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

//service kia lỗi liên tục thì tạm ngừng gọi, để request không phải xếp hàng chờ hết giờ
@Configuration
public class ResilienceConfig {

    @Bean
    public CircuitBreaker userCircuitBreaker() {
        //sai PIN là câu trả lời bình thường, không phải service bị lỗi
        return CircuitBreaker.of("user-service",
                settings().ignoreExceptions(UserServiceRejectedException.class).build());
    }

    @Bean
    public CircuitBreaker walletCircuitBreaker() {
        return CircuitBreaker.of("wallet-service", settings().build());
    }

    //quá nửa trong 20 lời gọi gần nhất bị lỗi thì ngừng 10 giây, rồi thử lại vài lời gọi
    private CircuitBreakerConfig.Builder settings() {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                //tự chuyển sang thử lại, vì lúc đang ngừng thì không request nào gọi tới để kích hoạt
                .automaticTransitionFromOpenToHalfOpenEnabled(true);
    }

}
