package com.dwallet.notification.infrastructure.adapter.persistence;

import com.dwallet.notification.AbstractIT;
import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.domain.model.Template;
import com.dwallet.notification.application.usecase.ForgetNotifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationRepositoryAdapterIT extends AbstractIT {

    @Autowired
    private NotificationRepositoryAdapter repository;

    @Autowired
    private ForgetNotifications forgetNotifications;

    @Test
    void shouldForgetNotificationsAfterNinetyDays() {
        var old = given("91 days");
        var recent = given("89 days");

        forgetNotifications.forgetOld();

        assertFalse(exists(old));
        assertTrue(exists(recent));
    }

    private UUID given(String age) {
        var eventId = UUID.randomUUID();
        repository.startAttempt(new Notification(eventId, "alice@example.com", Template.TRANSFER_SENT));
        jdbcTemplate.update("UPDATE notifications SET created_at = now() - CAST(? AS interval) WHERE event_id = ?",
                age, eventId);
        return eventId;
    }

    private boolean exists(UUID eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM notifications WHERE event_id = ?)", Boolean.class, eventId);
    }

}
