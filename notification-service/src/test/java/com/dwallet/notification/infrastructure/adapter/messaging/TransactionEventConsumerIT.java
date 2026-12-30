package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.notification.AbstractIT;
import com.dwallet.notification.application.domain.model.Transfer;
import com.dwallet.notification.application.usecase.NotifyTransfer;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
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
import org.springframework.kafka.retrytopic.RetryTopicHeaders;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@ExtendWith(OutputCaptureExtension.class)
class TransactionEventConsumerIT extends AbstractIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final UUID transactionId = UUID.randomUUID();

    private final String alice = "alice-" + transactionId + "@example.com";

    private final String bob = "bob-" + transactionId + "@example.com";

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @MockitoSpyBean
    private JavaMailSender mailSender;

    @Autowired
    private NotifyTransfer notifyTransfer;

    @Test
    void shouldEmailBothPartiesAboutCompletedTransfer() {
        send(completed(UUID.randomUUID()));

        var emails = awaitEmails(2);
        var sent = emailTo(alice, emails);
        assertEquals("Chuyển tiền thành công", sent.subject());
        assertTrue(sent.html().contains("Bob T***"));
        assertTrue(sent.html().contains("150.000 ₫"));
        //02:30 UTC is 09:30 in Vietnam
        assertTrue(sent.html().contains("09:30 01/03/2026"));
        var received = emailTo(bob, emails);
        assertEquals("Bạn vừa nhận được tiền", received.subject());
        assertTrue(received.html().contains("Alice N***"));
        assertTrue(received.html().contains("150.000 ₫"));
    }

    @Test
    void shouldEmailOnlySenderAboutFailedTransfer() {
        send(failed("INSUFFICIENT_FUNDS"));
        sendMarkerAndWait();

        var emails = emailsContaining(transactionId.toString());
        assertEquals(1, emails.size());
        assertEquals(alice, emails.getFirst().to());
        assertTrue(emails.getFirst().html().contains("Số dư không đủ"));
    }

    @Test
    void shouldNotEmailAgainWhenEventArrivesTwice() {
        var event = completed(UUID.randomUUID());
        send(event);
        send(event);
        sendMarkerAndWait();

        assertEquals(2, emailsContaining(transactionId.toString()).size());
    }

    @Test
    void shouldOnlyRetryRecipientThatDidNotGetTheEmail(CapturedOutput output) {
        //given mail server that rejects the sender twice
        var eventId = UUID.randomUUID();
        rejectAlice(2);

        send(completed(eventId));

        //then each of them gets one email
        var emails = awaitEmails(2);
        emailTo(alice, emails);
        emailTo(bob, emails);
        await().atMost(TIMEOUT).ignoreExceptions().untilAsserted(() -> {
            assertEquals(3, attempts(eventId, alice, "SENT"));
            assertEquals(1, attempts(eventId, bob, "SENT"));
        });
        assertTrue(output.getAll().contains("Could not send TRANSFER_SENT of event " + eventId));
        assertFalse(output.getAll().contains(alice));
        assertFalse(output.getAll().contains(bob));
    }

    @Test
    void shouldGiveUpAfterThreeRetriesAndSendWhenReplayed(CapturedOutput output) {
        //given mail server that rejects the sender in all four attempts
        var eventId = UUID.randomUUID();
        rejectAlice(4);
        send(completed(eventId));

        //then the event is set aside after all attempts, without the address in its headers
        var deadLetter = awaitDeadLetter();
        assertEquals(5, nextAttempt(deadLetter));
        deadLetter.headers().forEach(header ->
                assertFalse(new String(header.value(), StandardCharsets.UTF_8).contains(alice)));
        await().atMost(TIMEOUT).ignoreExceptions().untilAsserted(
                () -> assertEquals(4, attempts(eventId, alice, "FAILED")));
        assertEquals(bob, awaitEmails(1).getFirst().to());
        assertTrue(output.getAll().contains("Gave up on message"));
        assertFalse(output.getAll().contains(alice));
        assertFalse(output.getAll().contains(bob));

        //when it is replayed after the mail server recovers
        send(completed(eventId));

        //then only the sender gets another email
        emailTo(alice, awaitEmails(2));
        await().atMost(TIMEOUT).ignoreExceptions().untilAsserted(
                () -> assertEquals(5, attempts(eventId, alice, "SENT")));
    }

    @Test
    void shouldNotHoldBackLaterEventsWhileRetrying() {
        rejectAlice(1);
        send(completed(UUID.randomUUID()));

        sendMarkerAndWait();

        //the later event was sent while the first one was still waiting for its retry
        awaitEmails(2);
        var order = emailsContaining("150.000").stream().map(Email::to).toList();
        assertEquals(alice, order.getFirst());
    }

    @Test
    void shouldEmailOnceWhenTwoInstancesHandleTheSameEvent() throws Exception {
        //given mail server that is slow
        doAnswer(invocation -> {
            Thread.sleep(1_000);
            return invocation.callRealMethod();
        }).when(mailSender).send(any(MimeMessage.class));
        var eventId = UUID.randomUUID();
        var transfer = Transfer.builder().transactionId(transactionId)
                .senderEmail(alice).recipientEmail(bob).amount(150_000).build();

        try (var instances = Executors.newFixedThreadPool(2)) {
            Callable<Void> handle = () -> {
                notifyTransfer.transferCompleted(eventId, transfer);
                return null;
            };
            for (Future<Void> result : instances.invokeAll(List.of(handle, handle))) {
                result.get();
            }
        }

        assertEquals(2, emailsContaining(transactionId.toString()).size());
    }

    @Test
    void shouldSkipTransferCreatedBeforeEmailsWereStored() {
        send(completed(UUID.randomUUID())
                .replace("\"" + alice + "\"", "null")
                .replace("\"" + bob + "\"", "null"));
        sendMarkerAndWait();

        assertTrue(emailsContaining(transactionId.toString()).isEmpty());
    }

    @Test
    void shouldIgnoreOtherTransactionTypes() {
        send(completed(UUID.randomUUID()).replace("\"TRANSFER\"", "\"TOPUP\""));
        sendMarkerAndWait();

        assertTrue(emailsContaining(transactionId.toString()).isEmpty());
    }

    @Test
    void shouldNotTreatNameAsHtml() {
        send(completed(UUID.randomUUID()).replace("Bob T***", "<img src=x>"));

        assertTrue(emailTo(alice, awaitEmails(2)).html().contains("&lt;img src=x&gt;"));
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', value = {
            "\"amount\":150000, \"amount\":\"many\"",
            "\"amount\":150000, \"amount\":null",
            "\"type\":\"TRANSFER\", \"type\":null"
    })
    void shouldMoveEventThatCanNeverBeReadToDeadLetterTopic(String part, String replacement) {
        send(completed(UUID.randomUUID()).replace(part, replacement));

        //moved right after the first attempt
        assertEquals(2, nextAttempt(awaitDeadLetter()));
        //the next event is not blocked
        sendMarkerAndWait();
    }

    private String completed(UUID eventId) {
        return """
                {"eventId":"%s","eventType":"TransactionCompleted","eventVersion":1,"payload":{
                "transactionId":"%s","type":"TRANSFER","senderName":"Alice N***","userEmail":"%s",
                "counterpartyName":"Bob T***","counterpartyEmail":"%s","amount":150000,"currency":"VND",
                "completedAt":"2026-03-01T02:30:00Z"}}
                """.formatted(eventId, transactionId, alice, bob);
    }

    private String failed(String code) {
        return """
                {"eventId":"%s","eventType":"TransactionFailed","eventVersion":1,"payload":{
                "transactionId":"%s","type":"TRANSFER","userEmail":"%s","counterpartyName":"Bob T***",
                "amount":150000,"currency":"VND","failureCode":"%s"}}
                """.formatted(UUID.randomUUID(), transactionId, alice, code);
    }

    private void send(String message) {
        kafkaTemplate.send(TransactionEventConsumer.TOPIC, transactionId.toString(), message).join();
    }

    //event khác trên cùng partition: email của nó tới nơi thì các event gửi trước đã xử lý xong
    private void sendMarkerAndWait() {
        var marker = UUID.randomUUID().toString();
        send(completed(UUID.randomUUID()).replace(transactionId.toString(), marker));
        await().atMost(TIMEOUT).until(() -> emailsContaining(marker).size() >= 2);
    }

    private List<Email> awaitEmails(int count) {
        return await().atMost(TIMEOUT).until(
                () -> emailsContaining(transactionId.toString()), emails -> emails.size() == count);
    }

    private Email emailTo(String address, List<Email> emails) {
        var found = emails.stream().filter(email -> email.to().equals(address)).toList();
        assertEquals(1, found.size());
        return found.getFirst();
    }

    //máy chủ email từ chối alice trong số lần này
    private void rejectAlice(int times) {
        var failures = new AtomicInteger();
        doAnswer(invocation -> {
            MimeMessage message = invocation.getArgument(0);
            var to = message.getRecipients(Message.RecipientType.TO)[0].toString();
            if (to.equals(alice) && failures.incrementAndGet() <= times) {
                throw new MailSendException("Invalid address " + alice);
            }
            return invocation.callRealMethod();
        }).when(mailSender).send(any(MimeMessage.class));
    }

    private int attempts(UUID eventId, String recipient, String status) {
        return jdbcTemplate.queryForObject(
                "SELECT attempts FROM notifications WHERE event_id = ? AND recipient = ? AND status = ?",
                Integer.class, eventId, recipient, status);
    }

    private ConsumerRecord<String, String> awaitDeadLetter() {
        var config = Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            var partitions = List.of(new TopicPartition(TransactionEventConsumer.TOPIC + ".notification-service.dlt", 0));
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            return await().pollInSameThread().atMost(TIMEOUT).until(() -> consumer.poll(Duration.ofMillis(500))
                    .records(partitions.getFirst()).stream()
                    .filter(message -> message.key().equals(transactionId.toString()))
                    .findFirst(), Optional::isPresent).orElseThrow();
        }
    }

    //Spring ghi số thứ tự của lần thử kế tiếp vào header
    private int nextAttempt(ConsumerRecord<String, String> message) {
        return ByteBuffer.wrap(message.headers().lastHeader(RetryTopicHeaders.DEFAULT_HEADER_ATTEMPTS).value()).getInt();
    }

}
