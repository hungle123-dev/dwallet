package com.dwallet.user.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.Outbox;
import com.dwallet.user.application.port.UserEventPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@AllArgsConstructor
public class UserEventPublisher implements UserEventPort {

    public static final String TOPIC = "user.events.v1";

    private final Outbox outbox;

    @Override
    public void userRegistered(UUID userId) {
        outbox.add(TOPIC, "User", userId, "UserRegistered", new UserRegistered(userId));
    }

    private record UserRegistered(UUID userId) {
    }

}
