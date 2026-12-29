package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.notification.application.domain.model.Transfer;
import com.dwallet.notification.application.usecase.NotifyTransfer;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.kafka.retrytopic.SameIntervalTopicReuseStrategy;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
public class TransactionEventConsumer {

    public static final String TOPIC = "transaction.events.v1";

    public static final String DEAD_LETTER_SUFFIX = ".dlt";

    private final EventReader eventReader;

    private final ObjectReader payloadReader;

    private final NotifyTransfer notifyTransfer;

    public TransactionEventConsumer(EventReader eventReader, JsonMapper jsonMapper, NotifyTransfer notifyTransfer) {
        this.eventReader = eventReader;
        this.payloadReader = jsonMapper.readerFor(TransactionPayload.class)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.notifyTransfer = notifyTransfer;
    }

    //gửi lại sau 1, 5 và 25 phút qua các topic riêng, nên email lỗi không chặn event sau
    @RetryableTopic(
            attempts = "4",
            backOff = @BackOff(
                    delayString = "${dwallet.retry.first-delay}",
                    multiplier = 5,
                    maxDelayString = "${dwallet.retry.max-delay}"),
            //message sai khuôn thì vào thẳng DLT
            exclude = InvalidEventException.class,
            traversingCauses = "true",
            retryTopicSuffix = ".retry",
            dltTopicSuffix = DEAD_LETTER_SUFFIX,
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            //luôn đủ ba topic, dù cấu hình làm hai lần chờ bằng nhau
            sameIntervalTopicReuseStrategy = SameIntervalTopicReuseStrategy.MULTIPLE_TOPICS,
            //lỗi khi xử lý DLT thì chỉ ghi log, không gửi lại vào chính DLT
            dltStrategy = DltStrategy.FAIL_ON_ERROR)
    @KafkaListener(topics = TOPIC)
    public void consume(String message) {
        var event = eventReader.read(message);
        switch (event.eventType()) {
            case "TransactionCompleted" -> {
                if (isTransfer(event.payload())) {
                    notifyTransfer.transferCompleted(event.eventId(), toTransfer(event.payload()));
                }
            }
            case "TransactionFailed" -> {
                if (isTransfer(event.payload())) {
                    notifyTransfer.transferFailed(event.eventId(), toTransfer(event.payload()));
                }
            }
            default -> {
                //event khác của topic này không cần thông báo
            }
        }
    }

    //message vẫn nằm trong DLT để người vận hành xem và gửi lại
    @DltHandler
    public void giveUp(ConsumerRecord<String, String> message) {
        log.error("Gave up on message {}-{}@{}, key {}",
                message.topic(), message.partition(), message.offset(), message.key());
        try {
            notifyTransfer.giveUp(eventReader.read(message.value()).eventId());
        } catch (InvalidEventException e) {
            log.error("Message cannot be read: {}", e.getMessage());
        }
    }

    //nạp và rút tiền (M4) sẽ có mẫu email riêng
    private boolean isTransfer(JsonNode payload) {
        var type = payload.path("type");
        if (!type.isString()) {
            throw new InvalidEventException("Event payload is missing type");
        }
        return "TRANSFER".equals(type.asString());
    }

    private Transfer toTransfer(JsonNode json) {
        TransactionPayload payload;
        try {
            payload = payloadReader.readValue(json);
        } catch (JacksonException e) {
            //không kèm lỗi gốc: lỗi của Jackson có thể in lại nội dung, trong đó có email
            throw new InvalidEventException("Event payload has a wrong type");
        }
        if (payload.transactionId() == null || payload.amount() == null) {
            throw new InvalidEventException("Event payload is missing transactionId or amount");
        }
        return Transfer.builder()
                .transactionId(payload.transactionId())
                .senderName(payload.senderName())
                .senderEmail(payload.userEmail())
                .recipientName(payload.counterpartyName())
                .recipientEmail(payload.counterpartyEmail())
                .amount(payload.amount())
                .completedAt(payload.completedAt())
                .failureCode(payload.failureCode())
                .build();
    }

    private record TransactionPayload(
            UUID transactionId,
            String senderName,
            String userEmail,
            String counterpartyName,
            String counterpartyEmail,
            Long amount,
            Instant completedAt,
            String failureCode) {
    }

}
