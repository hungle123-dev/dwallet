package com.dwallet.transaction.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.time.Duration;

@Configuration
public class ClockConfig {

    //PostgreSQL chỉ lưu tới micro giây; cắt sẵn để kết quả lần đầu và lần gửi lại giống hệt nhau
    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1000));
    }

}
