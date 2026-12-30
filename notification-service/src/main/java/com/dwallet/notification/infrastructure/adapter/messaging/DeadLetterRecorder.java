package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.notification.application.usecase.GiveUpNotifications;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@AllArgsConstructor
public class DeadLetterRecorder {

    private final EventReader eventReader;

    private final GiveUpNotifications giveUpNotifications;

    //message vẫn nằm trong DLT để người vận hành xem và gửi lại
    public void record(ConsumerRecord<String, String> message) {
        log.error("Gave up on message {}-{}@{}, key {}",
                message.topic(), message.partition(), message.offset(), message.key());
        try {
            giveUpNotifications.giveUp(eventReader.read(message.value()).eventId());
        } catch (InvalidEventException e) {
            log.error("Message cannot be read: {}", e.getMessage());
        }
    }

}
