package com.dwallet.wallet.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.Inbox;
import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.wallet.application.usecase.OpenWallet;
import lombok.AllArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

@Component
@AllArgsConstructor
public class UserEventConsumer {

    public static final String TOPIC = "user.events.v1";

    private static final String CONSUMER = "wallet-service";

    private final EventReader eventReader;

    private final Inbox inbox;

    private final OpenWallet openWallet;

    //ghi nhận event và mở ví cùng thành công hoặc cùng không
    @KafkaListener(topics = TOPIC)
    @Transactional
    public void consume(String message) {
        var event = eventReader.read(message);
        if (!"UserRegistered".equals(event.eventType())) {
            return;
        }
        var userId = userId(event.payload());
        if (inbox.markProcessed(event.eventId(), CONSUMER)) {
            openWallet.open(userId);
        }
    }

    private UUID userId(JsonNode payload) {
        var value = payload.path("userId");
        try {
            return UUID.fromString(value.isString() ? value.asString() : "");
        } catch (IllegalArgumentException e) {
            throw new InvalidEventException("Event does not have a valid userId", e);
        }
    }

}
