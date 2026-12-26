package com.dwallet.user.config;

import com.dwallet.user.infrastructure.adapter.messaging.UserEventPublisher;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic userEvents() {
        return TopicBuilder.name(UserEventPublisher.TOPIC).partitions(3).replicas(1).build();
    }

}
