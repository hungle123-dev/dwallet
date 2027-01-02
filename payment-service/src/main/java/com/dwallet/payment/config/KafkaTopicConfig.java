package com.dwallet.payment.config;

import com.dwallet.payment.infrastructure.adapter.messaging.PaymentEventPublisher;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic paymentEvents() {
        return TopicBuilder.name(PaymentEventPublisher.TOPIC).partitions(3).replicas(1).build();
    }

}
