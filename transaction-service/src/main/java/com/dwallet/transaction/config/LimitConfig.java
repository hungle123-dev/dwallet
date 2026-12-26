package com.dwallet.transaction.config;

import com.dwallet.transaction.application.domain.model.LimitPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LimitPolicy.class)
public class LimitConfig {

}
