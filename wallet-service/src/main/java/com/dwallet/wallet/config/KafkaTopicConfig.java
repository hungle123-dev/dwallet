package com.dwallet.wallet.config;

import com.dwallet.common.event.inbox.InboxConfig;
import com.dwallet.wallet.infrastructure.adapter.messaging.UserEventConsumer;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic userEventsDeadLetter() {
        return TopicBuilder.name(InboxConfig.deadLetterTopic(UserEventConsumer.TOPIC, "wallet-service"))
                .partitions(1)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(30).toMillis()))
                .build();
    }

}
