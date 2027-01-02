package com.dwallet.wallet.infrastructure.adapter.messaging;

import com.dwallet.wallet.AbstractIT;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserEventConsumerIT extends AbstractIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @AfterEach
    void removeFailure() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS fail_insert ON accounts");
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS fail_insert ON processed_events");
    }

    @Test
    void shouldOpenWalletForRegisteredUser() {
        var userId = UUID.randomUUID();

        send(userId, userRegistered(UUID.randomUUID(), userId));

        awaitWallet(userId);
    }

    @Test
    void shouldIgnoreEventThatWasAlreadyProcessed() {
        //given processed event
        var eventId = UUID.randomUUID();
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var last = UUID.randomUUID();
        send(first, userRegistered(eventId, first));
        awaitWallet(first);

        //when a message with the same event id arrives, followed by a new one on the same partition
        send(first, userRegistered(eventId, second));
        send(first, userRegistered(UUID.randomUUID(), last));

        //then only the new one is processed
        awaitWallet(last);
        assertFalse(hasWallet(second));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "{}",
            "{\"eventId\":\"0193f2b0-1111-7aaa-8bbb-ccccdddd0001\",\"eventType\":\"UserRegistered\","
                    + "\"eventVersion\":1,\"payload\":{\"userId\":\"alice\"}}"
    })
    void shouldMoveMessageThatCanNeverBeReadToDeadLetterTopic(String message) {
        var key = UUID.randomUUID();
        var next = UUID.randomUUID();

        //when a broken message is followed by a good one
        send(key, message);
        send(key, userRegistered(UUID.randomUUID(), next));

        //then it is set aside and does not block the good one
        awaitDeadLetter(key);
        awaitWallet(next);
    }

    @Test
    void shouldIgnoreOtherEventTypes() {
        var key = UUID.randomUUID();
        var other = UUID.randomUUID();
        var next = UUID.randomUUID();

        send(key, userRegistered(UUID.randomUUID(), other).replace("UserRegistered", "KycStatusChanged"));
        send(key, userRegistered(UUID.randomUUID(), next));

        awaitWallet(next);
        assertFalse(hasWallet(other));
    }

    @Test
    void shouldMoveMessageToDeadLetterTopicAfterThreeRetries() {
        var userId = UUID.randomUUID();
        failInsert("accounts", "owner_id", userId, "check_violation");

        send(userId, userRegistered(UUID.randomUUID(), userId));

        awaitDeadLetter(userId);
        assertTrue(attempts() == 4, "attempts: " + attempts());
    }

    @Test
    void shouldKeepRetryingWhileDatabaseIsUnavailable() {
        //given database that cannot open the wallet for now
        var userId = UUID.randomUUID();
        failInsert("accounts", "owner_id", userId, "lock_not_available");
        send(userId, userRegistered(UUID.randomUUID(), userId));
        await().atMost(TIMEOUT).until(() -> attempts() > 4);

        //when it recovers
        removeFailure();

        //then the wallet is opened
        awaitWallet(userId);
    }

    //inbox dùng JdbcClient, không qua Hibernate, nên lỗi được dịch ở chỗ khác
    @Test
    void shouldKeepRetryingWhileInboxIsLocked() {
        //given inbox that cannot record the event for now
        var userId = UUID.randomUUID();
        var eventId = UUID.randomUUID();
        failInsert("processed_events", "event_id", eventId, "lock_not_available");
        send(userId, userRegistered(eventId, userId));
        await().atMost(TIMEOUT).until(() -> attempts() > 4);

        //when it recovers
        removeFailure();

        //then the wallet is opened
        awaitWallet(userId);
    }

    private String userRegistered(UUID eventId, UUID userId) {
        return """
                {"eventId":"%s","eventType":"UserRegistered","eventVersion":1,"payload":{"userId":"%s"},"extra":true}
                """.formatted(eventId, userId);
    }

    private void send(UUID key, String message) {
        kafkaTemplate.send(UserEventConsumer.TOPIC, key.toString(), message).join();
    }

    //thêm dòng có id này thì database báo lỗi; sequence đếm số lần thử vì không bị rollback
    private void failInsert(String table, String column, UUID id, String errorCode) {
        jdbcTemplate.execute("DROP SEQUENCE IF EXISTS insert_attempts");
        jdbcTemplate.execute("CREATE SEQUENCE insert_attempts");
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION fail_insert() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    PERFORM nextval('insert_attempts');
                    RAISE EXCEPTION 'failure made by test' USING ERRCODE = TG_ARGV[0];
                END;
                $$
                """);
        jdbcTemplate.execute("""
                CREATE TRIGGER fail_insert BEFORE INSERT ON %s
                FOR EACH ROW WHEN (NEW.%s = '%s') EXECUTE FUNCTION fail_insert('%s')
                """.formatted(table, column, id, errorCode));
    }

    private long attempts() {
        return jdbcTemplate.queryForObject(
                "SELECT CASE WHEN is_called THEN last_value ELSE 0 END FROM insert_attempts", Long.class);
    }

    private boolean hasWallet(UUID userId) {
        return walletService.read(userId).isPresent();
    }

    private void awaitWallet(UUID userId) {
        await().atMost(TIMEOUT).until(() -> hasWallet(userId));
    }

    private void awaitDeadLetter(UUID key) {
        var config = Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            var partitions = List.of(new TopicPartition(UserEventConsumer.TOPIC + ".wallet-service.dlt", 0));
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            await().pollInSameThread().atMost(TIMEOUT).until(() -> consumer.poll(Duration.ofMillis(500))
                    .records(partitions.getFirst()).stream()
                    .anyMatch(record -> record.key().equals(key.toString())));
        }
    }

}
