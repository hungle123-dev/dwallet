package com.dwallet.common.event;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.support.LoggingProducerListener;

@Configuration
public class KafkaLogConfig {

    //mặc định, gửi lỗi thì Spring Kafka in cả nội dung message, trong đó có thể có email
    @Bean
    public LoggingProducerListener<Object, Object> kafkaProducerListener() {
        var listener = new LoggingProducerListener<Object, Object>();
        listener.setIncludeContents(false);
        return listener;
    }

}
