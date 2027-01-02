package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.AbstractIT;
import com.dwallet.payment.application.domain.model.WebhookEvent;
import com.dwallet.payment.application.port.WebhookEventPort;
import io.restassured.RestAssured;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class WebhookIT extends AbstractIT {

    private final String eventId = "evt_" + UUID.randomUUID();

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private WebhookEventPort webhookPort;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void shouldRecordPaymentAndPublishIt() {
        String paymentId = openCheckout(500_000).extract().path("paymentId");

        deliver(webhook(eventId, "payment.succeeded", 500_000)).statusCode(200);

        assertEquals("SUCCEEDED", status());
        assertEquals(Instant.parse("2026-12-22T08:29:58Z"), jdbcTemplate.queryForObject(
                "SELECT provider_completed_at FROM payments WHERE transaction_id = ?",
                Timestamp.class, transactionId).toInstant());
        var event = awaitEvent();
        assertEquals("PaymentSucceeded", event.get("eventType").asString());
        var payload = event.get("payload");
        assertEquals(transactionId.toString(), payload.get("transactionId").asString());
        assertEquals(paymentId, payload.get("paymentId").asString());
        assertEquals(providerRef, payload.get("providerRef").asString());
        assertEquals(500_000, payload.get("amount").asLong());
        assertEquals("VND", payload.get("currency").asString());
    }

    @Test
    void shouldRecordFailedPayment() {
        openCheckout(500_000);

        deliver(webhook(eventId, "payment.failed", 500_000)).statusCode(200);

        assertEquals("FAILED", status());
        var event = awaitEvent();
        assertEquals("PaymentFailed", event.get("eventType").asString());
        assertEquals("PAYMENT_DECLINED", event.get("payload").get("reason").asString());
    }

    @Test
    void shouldIgnoreRepeatedWebhook() {
        openCheckout(500_000);
        var body = webhook(eventId, "payment.succeeded", 500_000);

        deliver(body).statusCode(200);
        deliver(body).statusCode(200);

        assertEquals(List.of("PaymentSucceeded"), events());
        assertEquals(1, savedWebhooks());
    }

    @Test
    void shouldRecordPaymentOnceWhenWebhooksArriveTogether() throws Exception {
        openCheckout(500_000);
        var body = webhook(eventId, "payment.succeeded", 500_000);

        //half of them have the same event id, the others are new events about the same payment
        var turn = new AtomicInteger();
        var statuses = runTogether(() -> deliver(turn.getAndIncrement() % 2 == 0
                ? body
                : webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 500_000))
                .extract().statusCode());

        assertEquals(Collections.nCopies(THREADS, 200), statuses);
        assertEquals(List.of("PaymentSucceeded"), events());
    }

    @Test
    void shouldAcceptWebhookAgainAfterSessionWasUnknown() {
        //webhook tới trước khi payment-service kịp lưu mã phiên
        var body = webhook(eventId, "payment.succeeded", 500_000);
        deliver(body).statusCode(404).body("code", is("RESOURCE_NOT_FOUND"));
        assertEquals(0, savedWebhooks());

        openCheckout(500_000);
        deliver(body).statusCode(200);

        assertEquals("SUCCEEDED", status());
        assertEquals(List.of("PaymentSucceeded"), events());
    }

    @ParameterizedTest
    @ValueSource(longs = {499_999, 500_001})
    void shouldNotReportSuccessWhenAmountIsDifferent(long amount, CapturedOutput output) {
        openCheckout(500_000);
        var nextCheck = nextCheckAt();

        deliver(webhook(eventId, "payment.succeeded", amount)).statusCode(200);

        assertEquals("PENDING", status());
        assertEquals(List.of(), events());
        assertEquals(1, savedWebhooks());
        assertTrue(output.getAll().contains("is for 500000 VND but the provider reports " + amount + " VND"));
        assertEquals(nextCheck, nextCheckAt());
    }

    @Test
    void shouldKeepFirstResult(CapturedOutput output) {
        openCheckout(500_000);
        deliver(webhook(eventId, "payment.succeeded", 500_000)).statusCode(200);

        deliver(webhook("evt_" + UUID.randomUUID(), "payment.failed", 500_000)).statusCode(200);

        assertEquals("SUCCEEDED", status());
        assertEquals(List.of("PaymentSucceeded"), events());
        assertTrue(output.getAll().contains("the provider now reports another result"));
    }

    @Test
    void shouldReportOtherAmountAfterPaymentIsRecorded(CapturedOutput output) {
        openCheckout(500_000);
        deliver(webhook(eventId, "payment.succeeded", 500_000)).statusCode(200);

        deliver(webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 400_000)).statusCode(200);

        assertEquals(List.of("PaymentSucceeded"), events());
        assertTrue(output.getAll().contains("the provider now reports another result"));
    }

    //cùng webhook đang được xử lý ở nơi khác quá lâu: cổng thanh toán phải nhận 503 để gửi lại
    @Test
    void shouldAskToSendAgainWhenSameWebhookIsStillBeingRecorded() {
        openCheckout(500_000);
        var body = webhook(eventId, "payment.succeeded", 500_000);
        var event = new WebhookEvent(eventId, sessionId, body, null);

        transactionTemplate.executeWithoutResult(holder -> {
            webhookPort.saveIfAbsent(event);
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                var waiting = executor.submit(() -> transactionTemplate.execute(status -> {
                    jdbcTemplate.execute("SET LOCAL lock_timeout = '100ms'");
                    return webhookPort.saveIfAbsent(event);
                }));
                var error = assertThrows(ExecutionException.class, waiting::get);
                assertInstanceOf(TransientDataAccessException.class, error.getCause());
            }
            holder.setRollbackOnly();
        });
    }

    @Test
    void shouldRejectWrongOrOldSignature() {
        openCheckout(500_000);
        var body = webhook(eventId, "payment.succeeded", 500_000);

        deliver(body, sign(body + " ", Instant.now())).statusCode(401).body("code", is("UNAUTHENTICATED"));
        deliver(body, sign(body, Instant.now().minusSeconds(330))).statusCode(401);
        RestAssured.given().contentType("application/json").body(body).post(WEBHOOK_PATH).then().statusCode(401);

        assertEquals("PENDING", status());
        assertEquals(0, savedWebhooks());
    }

    @Test
    void shouldAcceptFieldsAddedByProvider() {
        openCheckout(500_000);

        deliver(webhook(eventId, "payment.succeeded", 500_000).replace("{", "{\"note\":\"Cảm ơn\",")).statusCode(200);

        assertEquals("SUCCEEDED", status());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "null",
            "{}",
            "{\"eventId\":\"evt_1\",\"type\":\"payment.succeeded\",\"sessionId\":\"s\",\"currency\":\"VND\","
                    + "\"completedAt\":\"2026-12-22T08:29:58Z\"}",
            "{\"eventId\":\"evt_1\",\"type\":\"payment.refunded\",\"sessionId\":\"s\",\"amount\":1,"
                    + "\"currency\":\"VND\",\"completedAt\":\"2026-12-22T08:29:58Z\"}"
    })
    void shouldRejectContentItDoesNotUnderstand(String body) {
        deliver(body).statusCode(400).body("code", is("VALIDATION_ERROR"));
    }

    @Test
    void shouldOnlyOpenWebhookPathWithoutToken() {
        RestAssured.get(WEBHOOK_PATH).then().statusCode(401);
        RestAssured.post("/api/v1/payments").then().statusCode(401);
    }

    private int savedWebhooks() {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM webhook_events WHERE provider_event_id = ?", Integer.class, eventId);
    }

    private JsonNode awaitEvent() {
        try (var consumer = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.assign(IntStream.range(0, 3)
                    .mapToObj(partition -> new TopicPartition("payment.events.v1", partition))
                    .toList());
            var deadline = Instant.now().plusSeconds(20);
            while (Instant.now().isBefore(deadline)) {
                for (var message : consumer.poll(Duration.ofMillis(200))) {
                    if (transactionId.toString().equals(message.key())) {
                        return jsonMapper.readTree(message.value());
                    }
                }
            }
        }
        throw new AssertionError("No event about transaction " + transactionId);
    }

}
