package com.dwallet.user.infrastructure.adapter.messaging;

import com.dwallet.user.AbstractIT;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserEventPublisherIT extends AbstractIT {

    @Autowired
    private UserEventPublisher publisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void shouldPublishUserRegisteredOnce() {
        //given user
        var user = newUser();

        //when user is onboarded twice
        userService.onboard(user);
        userService.onboard(user);

        //then one event is published
        var messages = awaitMessages(user.id());
        assertEquals(1, messages.size());
        var event = messages.getFirst();
        assertEquals("UserRegistered", event.get("eventType").asString());
        assertEquals("user-service", event.get("producer").asString());
        assertEquals(user.id().toString(), event.get("payload").get("userId").asString());
        assertEquals(1, eventsOf(user.id()));
    }

    @Test
    void shouldForgetEventWhenTransactionRollsBack() {
        var userId = UUID.randomUUID();

        transactionTemplate.executeWithoutResult(status -> {
            publisher.userRegistered(userId);
            status.setRollbackOnly();
        });

        assertEquals(0, eventsOf(userId));
    }

    @Test
    void shouldNotAcceptEventOutsideTransaction() {
        var userId = UUID.randomUUID();

        assertThrows(IllegalTransactionStateException.class, () -> publisher.userRegistered(userId));
    }

    private int eventsOf(UUID userId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM outbox WHERE aggregate_id = ?", Integer.class, userId);
    }

    //chờ event đầu tiên, rồi đọc thêm một lúc để thấy cả bản gửi thừa nếu có
    private List<JsonNode> awaitMessages(UUID key) {
        var config = Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            var partitions = IntStream.range(0, 3)
                    .mapToObj(partition -> new TopicPartition(UserEventPublisher.TOPIC, partition))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);

            var messages = new ArrayList<JsonNode>();
            var deadline = Instant.now().plusSeconds(20);
            while (Instant.now().isBefore(deadline)) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (record.key().equals(key.toString())) {
                        messages.add(jsonMapper.readTree(record.value()));
                        deadline = Instant.now().plusSeconds(2);
                    }
                }
            }
            return messages;
        }
    }

}
