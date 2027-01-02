package com.dwallet.wallet.config;

import com.dwallet.common.event.inbox.InboxConfig;
import com.dwallet.wallet.infrastructure.adapter.messaging.UserEventConsumer;
import com.dwallet.wallet.infrastructure.adapter.messaging.WalletCommandConsumer;
import com.dwallet.wallet.infrastructure.adapter.messaging.WalletEventPublisher;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic walletCommands() {
        return TopicBuilder.name(WalletCommandConsumer.TOPIC).partitions(6).replicas(1).build();
    }

    @Bean
    public NewTopic walletEvents() {
        return TopicBuilder.name(WalletEventPublisher.TOPIC).partitions(6).replicas(1).build();
    }

    @Bean
    public NewTopic walletCommandsDeadLetter() {
        return deadLetterOf(WalletCommandConsumer.TOPIC);
    }

    @Bean
    public NewTopic userEventsDeadLetter() {
        return deadLetterOf(UserEventConsumer.TOPIC);
    }

    private NewTopic deadLetterOf(String topic) {
        return TopicBuilder.name(InboxConfig.deadLetterTopic(topic, "wallet-service"))
                .partitions(1)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(30).toMillis()))
                .build();
    }

}
