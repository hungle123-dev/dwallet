package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.notification.application.usecase.NotifyKyc;
import lombok.AllArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
@AllArgsConstructor
public class UserEventConsumer {

    public static final String TOPIC = "user.events.v1";

    private final EventReader eventReader;

    private final NotifyKyc notifyKyc;

    private final DeadLetterRecorder deadLetterRecorder;

    @EmailRetryTopic
    @KafkaListener(topics = TOPIC)
    public void consume(String message) {
        var event = eventReader.read(message);
        if (!"KycStatusChanged".equals(event.eventType())) {
            return;
        }
        if (event.occurredAt() == null) {
            throw new InvalidEventException("Event is missing occurredAt");
        }
        var payload = event.payload();
        var email = text(payload, "email");
        switch (text(payload, "newStatus")) {
            case "VERIFIED" -> notifyKyc.kycVerified(event.eventId(), email, event.occurredAt());
            case "REJECTED" -> notifyKyc.kycRejected(
                    event.eventId(), email, event.occurredAt(), text(payload, "reason"));
            default -> throw new InvalidEventException("Event has an unknown newStatus");
        }
    }

    @DltHandler
    public void giveUp(ConsumerRecord<String, String> message) {
        deadLetterRecorder.record(message);
    }

    private String text(JsonNode payload, String field) {
        var value = payload.path(field);
        if (!value.isString()) {
            throw new InvalidEventException("Event payload is missing " + field);
        }
        return value.asString();
    }

}
