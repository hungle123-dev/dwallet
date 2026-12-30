package com.dwallet.transaction.infrastructure.adapter.messaging;

import com.dwallet.transaction.AbstractIT;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.service.TransactionRecorder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import io.restassured.response.ValidatableResponse;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class TransactionEventPublisherIT extends AbstractIT {

    private final UUID sender = UUID.randomUUID();

    private final UUID recipient = UUID.randomUUID();

    @Autowired
    private TransactionRecorder recorder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void stubUserService() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users"))
                .willReturn(okJson(user(recipient, "Bob T***", "bob@example.com"))));
        SERVICES.stubFor(post(urlEqualTo("/internal/users/" + sender + "/pin/verify"))
                .willReturn(okJson(user(sender, "Alice N***", "alice@example.com"))));
    }

    @Test
    void shouldPublishCompletedTransferOnce() {
        ledgerAnswers(aResponse().withStatus(201));
        var key = UUID.randomUUID();

        //when the same request is sent twice
        String id = transfer(key).statusCode(200).extract().path("transactionId");
        transfer(key).statusCode(200);

        //then
        var messages = awaitMessages(id);
        assertEquals(1, messages.size());
        assertEquals("TransactionCompleted", messages.getFirst().get("eventType").asString());
        var payload = messages.getFirst().get("payload");
        assertEquals(id, payload.get("transactionId").asString());
        assertEquals("TRANSFER", payload.get("type").asString());
        assertEquals("Alice N***", payload.get("senderName").asString());
        assertEquals("alice@example.com", payload.get("userEmail").asString());
        assertEquals("Bob T***", payload.get("counterpartyName").asString());
        assertEquals("bob@example.com", payload.get("counterpartyEmail").asString());
        assertEquals(150_000, payload.get("amount").asLong());
        assertTrue(Instant.parse(payload.get("completedAt").asString()).isBefore(Instant.now()));
    }

    @Test
    void shouldPublishFailedTransfer() {
        ledgerAnswers(aResponse().withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"INSUFFICIENT_FUNDS\"}"));

        String id = transfer(UUID.randomUUID()).statusCode(422).extract().path("transactionId");

        var messages = awaitMessages(id);
        assertEquals(1, messages.size());
        assertEquals("TransactionFailed", messages.getFirst().get("eventType").asString());
        var payload = messages.getFirst().get("payload");
        assertEquals("alice@example.com", payload.get("userEmail").asString());
        assertEquals("INSUFFICIENT_FUNDS", payload.get("failureCode").asString());
    }

    @Test
    void shouldHaveNoEventWhileResultIsUnknown() {
        ledgerAnswers(aResponse().withStatus(503));

        String id = transfer(UUID.randomUUID()).statusCode(202).extract().path("transactionId");

        assertEquals(0, events(id, "true"));
    }

    @Test
    void shouldForgetEventWhenTransactionRollsBack() {
        ledgerAnswers(aResponse().withStatus(503));
        String id = transfer(UUID.randomUUID()).statusCode(202).extract().path("transactionId");

        Transaction completed = transactionTemplate.execute(status -> {
            var transaction = recorder.complete(UUID.fromString(id));
            status.setRollbackOnly();
            return transaction;
        });

        assertEquals(id, completed.getId().toString());
        assertEquals(0, events(id, "true"));
    }

    @Test
    void shouldTransferWhileKafkaIsDownAndPublishLater(CapturedOutput output) throws Exception {
        ledgerAnswers(aResponse().withStatus(201));
        var docker = KAFKA.getDockerClient();
        String id;

        docker.pauseContainerCmd(KAFKA.getContainerId()).exec();
        try {
            id = transfer(UUID.randomUUID()).statusCode(200).extract().path("transactionId");
            //đủ lâu để lần gửi đầu tiên hết giờ
            Thread.sleep(6_000);
            assertEquals(1, events(id, "published_at IS NULL"));
        } finally {
            docker.unpauseContainerCmd(KAFKA.getContainerId()).exec();
        }

        assertFalse(awaitMessages(id).isEmpty());
        //gửi lỗi được ghi log, nhưng không có nội dung event
        assertTrue(output.getAll().contains("Could not publish event"));
        assertFalse(output.getAll().contains("\"eventId\""));
    }

    private void ledgerAnswers(ResponseDefinitionBuilder response) {
        SERVICES.stubFor(post(urlEqualTo("/internal/postings")).willReturn(response));
    }

    private ValidatableResponse transfer(UUID key) {
        return givenUser(sender)
                .header("Idempotency-Key", key.toString())
                .contentType("application/json")
                .body(Map.of("recipientPhone", "+84900000002",
                        "amount", Map.of("amount", 150_000, "currency", "VND"), "pin", "281947"))
                .post("/api/v1/transfers")
                .then();
    }

    private String user(UUID id, String maskedName, String email) {
        return "{\"id\":\"%s\",\"maskedName\":\"%s\",\"email\":\"%s\",\"kycStatus\":\"VERIFIED\"}"
                .formatted(id, maskedName, email);
    }

    private int events(String transactionId, String condition) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM outbox WHERE aggregate_id = ? AND " + condition,
                Integer.class, UUID.fromString(transactionId));
    }

    //chờ event đầu tiên, rồi đọc thêm một lúc để thấy cả bản gửi thừa nếu có
    private List<JsonNode> awaitMessages(String key) {
        var config = Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            var partitions = IntStream.range(0, 6)
                    .mapToObj(partition -> new TopicPartition(TransactionEventPublisher.TOPIC, partition))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);

            var messages = new ArrayList<JsonNode>();
            var deadline = Instant.now().plusSeconds(20);
            while (Instant.now().isBefore(deadline)) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (record.key().equals(key)) {
                        messages.add(jsonMapper.readTree(record.value()));
                        deadline = Instant.now().plusSeconds(2);
                    }
                }
            }
            return messages;
        }
    }

}
