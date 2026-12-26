package com.dwallet.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class InternalApiConfig {

    //không có route nào cho /internal/**, nên ai gọi cũng nhận 404 như một đường dẫn không tồn tại
    @Bean
    @Order(1)
    public SecurityFilterChain internalApiFilterChain(HttpSecurity http) {
        return http
                .securityMatcher("/internal/**")
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

}
