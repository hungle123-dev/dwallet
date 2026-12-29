package com.dwallet.notification.config;

import com.dwallet.common.event.inbox.InboxConfig;
import com.dwallet.notification.infrastructure.adapter.messaging.TransactionEventConsumer;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

@Configuration
public class KafkaTopicConfig {

    //khai giống bên gửi: service này khởi động trước thì topic vẫn có đủ partition
    @Bean
    public NewTopic transactionEvents() {
        return TopicBuilder.name(TransactionEventConsumer.TOPIC).partitions(6).replicas(1).build();
    }

    @Bean
    public NewTopic transactionEventsDeadLetter() {
        return TopicBuilder.name(TransactionEventConsumer.TOPIC + InboxConfig.DEAD_LETTER_SUFFIX)
                .partitions(1)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(30).toMillis()))
                .build();
    }

}
