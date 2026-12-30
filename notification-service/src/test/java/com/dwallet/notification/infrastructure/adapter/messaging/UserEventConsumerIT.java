package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.notification.AbstractIT;
import jakarta.mail.internet.MimeMessage;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@ExtendWith(OutputCaptureExtension.class)
class UserEventConsumerIT extends AbstractIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final UUID userId = UUID.randomUUID();

    private final String email = userId + "@example.com";

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @MockitoSpyBean
    private JavaMailSender mailSender;

    @Test
    void shouldEmailVerifiedUser() {
        send(kycChanged("VERIFIED", null));

        var sent = awaitEmail(email);
        assertEquals(email, sent.to());
        assertEquals("Đã xác minh danh tính", sent.subject());
        //02:30 UTC is 09:30 in Vietnam
        assertTrue(sent.html().contains("09:30 01/03/2026"));
    }

    @ParameterizedTest
    @CsvSource({
            "INVALID_ID_NUMBER, phải có đúng 12 chữ số",
            "ID_NUMBER_TAKEN, đã được xác minh cho tài khoản khác",
            "SOMETHING_NEW, Thông tin không hợp lệ"
    })
    void shouldEmailRejectedUserWithReason(String reason, String text) {
        send(kycChanged("REJECTED", reason));

        var sent = awaitEmail(email);
        assertEquals("Chưa xác minh được danh tính", sent.subject());
        assertTrue(sent.html().contains(text));
        assertTrue(sent.html().contains("09:30 01/03/2026"));
    }

    @Test
    void shouldNotEmailAgainWhenEventArrivesTwice() {
        var event = kycChanged("VERIFIED", null);
        send(event);
        send(event);
        sendMarkerAndWait();

        assertEquals(1, emailsContaining(email).size());
    }

    @Test
    void shouldIgnoreOtherUserEvents() {
        send(kycChanged("VERIFIED", null).replace("KycStatusChanged", "UserRegistered"));
        sendMarkerAndWait();

        assertTrue(emailsContaining(email).isEmpty());
    }

    @Test
    void shouldSendAgainAfterMailServerRecovers(CapturedOutput output) {
        //given mail server that rejects the first attempt
        doThrow(new MailSendException("Invalid address " + email)).doCallRealMethod()
                .when(mailSender).send(any(MimeMessage.class));

        send(kycChanged("VERIFIED", null));

        awaitEmail(email);
        assertFalse(output.getAll().contains(email));
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', value = {
            "\"newStatus\":\"REJECTED\", \"newStatus\":\"UNKNOWN\"",
            "\"reason\":\"ID_NUMBER_TAKEN\", \"reason\":null",
            "\"email\", \"mail\"",
            "\"occurredAt\", \"at\""
    })
    void shouldMoveEventThatCanNeverBeReadToOwnDeadLetterTopic(String part, String replacement) {
        send(kycChanged("REJECTED", "ID_NUMBER_TAKEN").replace(part, replacement));

        awaitDeadLetter();
        //the next event is not blocked
        sendMarkerAndWait();
    }

    private String kycChanged(String newStatus, String reason) {
        return """
                {"eventId":"%s","eventType":"KycStatusChanged","eventVersion":1,"occurredAt":"2026-03-01T02:30:00Z","payload":{"userId":"%s",
                "email":"%s","oldStatus":"PENDING","newStatus":"%s","reason":%s}}
                """.formatted(UUID.randomUUID(), userId, email, newStatus,
                reason == null ? null : "\"" + reason + "\"");
    }

    private void send(String message) {
        kafkaTemplate.send(UserEventConsumer.TOPIC, userId.toString(), message).join();
    }

    //event khác trên cùng partition: email của nó tới nơi thì các event gửi trước đã xử lý xong
    private void sendMarkerAndWait() {
        var marker = UUID.randomUUID() + "@example.com";
        send(kycChanged("VERIFIED", null).replace(email, marker));
        awaitEmail(marker);
    }

    private Email awaitEmail(String address) {
        return await().atMost(TIMEOUT)
                .until(() -> emailsContaining(address), emails -> emails.size() == 1).getFirst();
    }

    private void awaitDeadLetter() {
        var config = Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            var partitions = List.of(new TopicPartition(UserEventConsumer.TOPIC + ".notification-service.dlt", 0));
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            await().pollInSameThread().atMost(TIMEOUT).until(() -> consumer.poll(Duration.ofMillis(500))
                    .records(partitions.getFirst()).stream()
                    .anyMatch(record -> record.key().equals(userId.toString())));
        }
    }

}
